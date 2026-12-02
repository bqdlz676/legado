#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · D-09 马克思（D18 三件套）条目数据构建与校验脚本（纯标准库、幂等、默认只写本包产物）。

规格锚点（备案逐字）:
  - 备案 :720「D18 三件套：①生平时间轴 + 著作年表（底部金线 1818—1883 篆章节点，
    本年内容含当年年龄/事件/同期世界史，点著作开半屏 Sheet 显示核心概念摘要 + 原文摘录，
    右上角「恩」切恩格斯时间轴 1818—1895）②概念地图（力导向，节点=概念，点开显示首次提出
    年份 + 著作 + 原文 + 前后概念）③全球行迹（3D 地球仪，马克思暖金实线 / 恩格斯铜虚线，
    巴黎·布鲁塞尔·伦敦三处交汇点呼吸光晕，底部时间轴 1818—1895）」。
  - 备案 :955-961 数据源口径：「Marx/Engels 著作公版 + 中文译本（中央编译局）+
    Marxists Internet Archive + Wikidata（CC0）+ Wikipedia（CC BY-SA 标注）」；
    「只用公开出版物 + 公版信息 + 标注出处，不用内部/涉密数据」。

本脚本职责:
  1. --update：以内置只读种子（逐条带来源与许可）生成 topics/marx/ 下五件产物 +
     unresolved TSV，重算逐条 sha256/条数/许可分布，写出 topic_marx_manifest.json。
  2. --check：只校验 + 比对磁盘清单，不一致即退出码 1；不写任何文件、不联网。

红线:
  - 年份、篇名、地名、引文必须可回源；取不到的条目入 marx_unresolved.tsv 并计数，脚本不凭记忆补。
  - 纯标准库；不联网（取源结果已快照到 data_scripts/_cache/marx-20261202/）；
    不碰 Kotlin；不本地编译；不做 git 写；不改既有地名表与他人产物。
  - 开源包（luowen-data）只收公版原文 + CC0；DBpedia(BY-SA) 与编译局/人民出版社译本禁入，
    两边分目录存放并各带 license 字段。

用法:
  python3 data_scripts/build-marx-data.py            # 校验并重写产物与清单（幂等）
  python3 data_scripts/build-marx-data.py --check   # 只校验，比对清单（门禁口径）

末行固定: `MARX-DATA: OK（年份 N / 事件 E / 著作 W / 概念 C / 行迹 R）`；未过则 `MARX-DATA: FAIL(...)`。
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import sys
from datetime import date

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MARX_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "topics", "marx")
CACHE_DIR = os.path.join(REPO_ROOT, "data_scripts", "_cache", "marx-20261202")
MANIFEST_NAME = "topic_marx_manifest.json"

# 产物文件名（清单登记用；清单自身不登记，避免自引用哈希漂移）
DATA_FILES = [
    "timeline.json",
    "concepts.json",
    "routes.json",
    "sources.md",
    "marx_unresolved.tsv",
]

# ── 覆盖下限（任务书硬要求；未达标在 --check 中如实报赤字，不补造条目） ──
MIN_YEARS = 60
MIN_CONCEPTS = 25
MIN_MARX_ROUTES = 8
MIN_ENGELS_ROUTES = 5
YEAR_LO, YEAR_HI = 1818, 1895  # 时间轴大区间：马克思 1818—1883，恩格斯 1820—1895
KEY_YEARS = [1818, 1835, 1841, 1844, 1848, 1864, 1867, 1871, 1883]

BIRTH_YEAR = {"marx": 1818, "engels": 1820}
ALLOWED_KIND = {"著作", "论文", "书信", "手稿"}
ALLOWED_CONFIDENCE = {"high", "medium", "low"}

# ── 许可分层（短码 ↔ sources.md 全称；openPackage: 是否允许进 luowen-data 开源包） ──
LICENSES = {
    "PD-ORIGINAL": {
        "full": "原著公版（作者去世逾 70 年；本包未取到原文，仅著作事实层标注公版属性）",
        "openPackage": True,
    },
    "TRANSLATION-CPC-PENDING": {
        "full": "中文译文（中央编译局/人民出版社通行译本选段）；译本版权状态待复核，原著为公版",
        "openPackage": False,
    },
    "DBPEDIA-BYSA": {
        "full": "DBpedia 抽取自 Wikipedia 的结构化事实，CC BY-SA 3.0；app 侧署名使用",
        "openPackage": False,
    },
    "GEO-FACT": {
        "full": "仓内既有世界地名坐标表（D3 地名层）事实坐标；今址概位",
        "openPackage": False,
    },
    "SPEC-ANCHOR": {
        "full": "仓内规格/流水登记锚点（非外部事实源；仅作流程锚点，不替代史实出处）",
        "openPackage": False,
    },
}

# ── 来源登记（每条 data 的 source 字段都必须能在此查到） ──
SOURCES = {
    "S1": {
        "name": "DBpedia 实体条目（Karl_Marx / Friedrich_Engels / 城市实体）",
        "license": "DBPEDIA-BYSA",
        "retrieved": "2026-12-02",
        "url": "https://dbpedia.org/data/Karl_Marx.json ; https://dbpedia.org/data/Friedrich_Engels.json ; https://dbpedia.org/sparql",
        "scope": "生卒日期与地点、教育经历、学位/导师、政党归属、配偶、概念名词、城市经纬度；只取结构化事实，不复制 Wikipedia 正文",
        "cache": "data_scripts/_cache/marx-20261202/dbp_persons_facts.json ; dbp_coords.json",
    },
    "S2a": {
        "name": "仓外既存选读件 makesi.txt（人民出版社通行译本选段）",
        "license": "TRANSLATION-CPC-PENDING",
        "retrieved": "2026-12-02",
        "url": "仓内快照：data_scripts/_cache/marx-20261202/src_makesi.txt（原文件位于并行 LlmApp 资产目录）",
        "scope": "著作篇名、原著年代、概念中文摘录；译文依据人民出版社通行译本，原著作者作品为公版",
    },
    "S2b": {
        "name": "仓外既存选读件 cn_makesi_x.txt（中央编译局通行译本选段）",
        "license": "TRANSLATION-CPC-PENDING",
        "retrieved": "2026-12-02",
        "url": "仓内快照：data_scripts/_cache/marx-20261202/src_cn_makesi_x.txt",
        "scope": "《1844 年经济学哲学手稿》《资本论》第二/三卷选段与章次；原著公版",
    },
    "S2c": {
        "name": "仓外既存选读件 cn_makesi_zz.txt（中央编译局通行译本选段）",
        "license": "TRANSLATION-CPC-PENDING",
        "retrieved": "2026-12-02",
        "url": "仓内快照：data_scripts/_cache/marx-20261202/src_cn_makesi_zz.txt",
        "scope": "《共产党宣言》《德意志意识形态·费尔巴哈》《哥达纲领批判》《社会主义从空想到科学的发展》选段；原著公版",
    },
    "S3": {
        "name": "仓内既有世界地名坐标表 world_place.txt（D3 地名层）",
        "license": "GEO-FACT",
        "retrieved": "2026-12-02",
        "url": "app/src/main/assets/world_place.txt",
        "scope": "巴黎等 DBpedia 缺坐标城市的今址概位；精度到城市级",
    },
    "S4": {
        "name": "仓内规格/流水登记锚点",
        "license": "SPEC-ANCHOR",
        "retrieved": "2026-12-02",
        "url": "docs/流水-2026-11-24-15点后-逐字.md:320,:322；落文-全规格备案-含凭据.md:720,:955-961",
        "scope": "专题内已登记的事件/城市锚点；非外部史实出处，涉具体年份仍以 S1/S2 为准",
    },
}


# =========================================================================== #
# 种子数据（本脚本唯一可写的数据来源；逐条带来源/许可；取不到的条目入 UNRESOLVED）
# =========================================================================== #

# 时间轴条目：person / year / events[] / works[] / worldContext[]
# age 由脚本按 BIRTH_YEAR 计算，不手填。
TIMELINE_SEED = [
    # ── 马克思 ────────────────────────────────────────────────────────────
    {
        "person": "marx", "year": 1818,
        "events": [
            {"text": "5 月 5 日生于特里尔（普鲁士王国）。", "source": "S1", "confidence": "high", "license": "DBPEDIA-BYSA"},
        ],
        "works": [], "worldContext": [],
    },
    {
        "person": "marx", "year": 1836,
        "events": [
            {"text": "1836 年特里尔学生「白马」留影中包含马克思；其后先后就读波恩大学、柏林大学、耶拿大学。",
             "source": "S1", "confidence": "medium", "license": "DBPEDIA-BYSA"},
        ],
        "works": [], "worldContext": [],
    },
    {
        "person": "marx", "year": 1841,
        "events": [
            {"text": "博士论文《德谟克利特与伊壁鸠鲁自然哲学之差别》完成，获耶拿大学哲学博士学位；博士导师布鲁诺·鲍威尔。",
             "source": "S1", "confidence": "high", "license": "DBPEDIA-BYSA"},
        ],
        "works": [
            {"title": "德谟克利特与伊壁鸠鲁自然哲学之差别（博士论文）", "year": 1841, "kind": "论文",
             "source": "S1", "license": "DBPEDIA-BYSA"},
        ],
        "worldContext": [],
    },
    {
        "person": "marx", "year": 1843,
        "events": [
            {"text": "6 月 19 日与燕妮·冯·威斯特华伦结婚。", "source": "S1", "confidence": "high", "license": "DBPEDIA-BYSA"},
        ],
        "works": [], "worldContext": [],
    },
    {
        "person": "marx", "year": 1844,
        "events": [
            {"text": "巴黎手稿完成，提出异化劳动（规格流水登记锚点）。", "source": "S4", "confidence": "medium", "license": "SPEC-ANCHOR"},
            {"text": "同年西里西亚纺织工人起义（规格流水登记锚点）。", "source": "S4", "confidence": "medium", "license": "SPEC-ANCHOR"},
        ],
        "works": [
            {"title": "1844 年经济学哲学手稿", "year": 1844, "kind": "手稿", "source": "S2b", "license": "TRANSLATION-CPC-PENDING"},
            {"title": "黑格尔法哲学批判·导言", "year": 1844, "kind": "论文", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
            {"title": "论犹太人问题", "year": 1844, "kind": "论文", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "marx", "year": 1845,
        "events": [],
        "works": [
            {"title": "神圣家族（与恩格斯合著）", "year": 1845, "kind": "著作", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
            {"title": "关于费尔巴哈的提纲", "year": 1845, "kind": "论文", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "marx", "year": 1846,
        "events": [],
        "works": [
            {"title": "德意志意识形态（与恩格斯合著，1845—1846）", "year": 1846, "kind": "手稿", "source": "S2c", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "marx", "year": 1847,
        "events": [],
        "works": [
            {"title": "哲学的贫困", "year": 1847, "kind": "著作", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
            {"title": "雇佣劳动与资本", "year": 1847, "kind": "论文", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "marx", "year": 1848,
        "events": [],
        "works": [
            {"title": "共产党宣言（与恩格斯合著）", "year": 1848, "kind": "著作", "source": "S2c", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "marx", "year": 1850,
        "events": [],
        "works": [
            {"title": "1848 年至 1850 年的法兰西阶级斗争", "year": 1850, "kind": "著作", "source": "S1", "confidence": "medium", "license": "DBPEDIA-BYSA"},
        ],
        "worldContext": [],
    },
    {
        "person": "marx", "year": 1851,
        "events": [
            {"text": "寓居伦敦苏霍区迪恩街 28 号（1851—1856）。", "source": "S1", "confidence": "medium", "license": "DBPEDIA-BYSA"},
        ],
        "works": [], "worldContext": [],
    },
    {
        "person": "marx", "year": 1852,
        "events": [],
        "works": [
            {"title": "路易·波拿巴的雾月十八日", "year": 1852, "kind": "著作", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
            {"title": "致约·魏德迈书信（1852-03-05）", "year": 1852, "kind": "书信", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "marx", "year": 1857,
        "events": [],
        "works": [
            {"title": "1857—1858 年经济学手稿", "year": 1857, "kind": "手稿", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "marx", "year": 1859,
        "events": [],
        "works": [
            {"title": "政治经济学批判·序言", "year": 1859, "kind": "论文", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "marx", "year": 1861,
        "events": [
            {"text": "1861 年 5 月肖像留影（人物肖像档案）。", "source": "S1", "confidence": "medium", "license": "DBPEDIA-BYSA"},
        ],
        "works": [], "worldContext": [],
    },
    {
        "person": "marx", "year": 1862,
        "events": [],
        "works": [
            {"title": "剩余价值理论（1862—1863）", "year": 1862, "kind": "手稿", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "marx", "year": 1865,
        "events": [],
        "works": [
            {"title": "工资、价格和利润", "year": 1865, "kind": "论文", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "marx", "year": 1867,
        "events": [],
        "works": [
            {"title": "资本论·第一卷", "year": 1867, "kind": "著作", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "marx", "year": 1871,
        "events": [],
        "works": [
            {"title": "法兰西内战", "year": 1871, "kind": "著作", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "marx", "year": 1872,
        "events": [],
        "works": [
            {"title": "论住宅问题（恩格斯）", "year": 1872, "kind": "论文", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "marx", "year": 1873,
        "events": [],
        "works": [
            {"title": "论权威（恩格斯）", "year": 1873, "kind": "论文", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
            {"title": "自然辩证法（恩格斯，1873—1883）", "year": 1873, "kind": "手稿", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "marx", "year": 1875,
        "events": [],
        "works": [
            {"title": "哥达纲领批判", "year": 1875, "kind": "著作", "source": "S2c", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "marx", "year": 1876,
        "events": [],
        "works": [
            {"title": "劳动在从猿到人转变过程中的作用（恩格斯）", "year": 1876, "kind": "论文", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "marx", "year": 1878,
        "events": [],
        "works": [
            {"title": "反杜林论（恩格斯）", "year": 1878, "kind": "著作", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "marx", "year": 1880,
        "events": [],
        "works": [
            {"title": "社会主义从空想到科学的发展（恩格斯）", "year": 1880, "kind": "著作", "source": "S2c", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "marx", "year": 1881,
        "events": [
            {"text": "12 月 2 日燕妮·冯·威斯特华伦去世。", "source": "S1", "confidence": "high", "license": "DBPEDIA-BYSA"},
        ],
        "works": [], "worldContext": [],
    },
    {
        "person": "marx", "year": 1883,
        "events": [
            {"text": "3 月 14 日卒于伦敦。", "source": "S1", "confidence": "high", "license": "DBPEDIA-BYSA"},
        ],
        "works": [
            {"title": "在马克思墓前的讲话（恩格斯）", "year": 1883, "kind": "论文", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "engels", "year": 1884,
        "events": [],
        "works": [
            {"title": "家庭、私有制和国家的起源（恩格斯）", "year": 1884, "kind": "著作", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "marx", "year": 1885,
        "events": [],
        "works": [
            {"title": "资本论·第二卷（恩格斯整理遗稿）", "year": 1885, "kind": "著作", "source": "S2b", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "engels", "year": 1886,
        "events": [],
        "works": [
            {"title": "路德维希·费尔巴哈和德国古典哲学的终结（恩格斯）", "year": 1886, "kind": "著作", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "marx", "year": 1894,
        "events": [],
        "works": [
            {"title": "资本论·第三卷（恩格斯整理遗稿）", "year": 1894, "kind": "著作", "source": "S2b", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    # ── 恩格斯 ────────────────────────────────────────────────────────────
    {
        "person": "engels", "year": 1820,
        "events": [
            {"text": "11 月 28 日生于巴门（普鲁士王国）。", "source": "S1", "confidence": "high", "license": "DBPEDIA-BYSA"},
        ],
        "works": [], "worldContext": [],
    },
    {
        "person": "engels", "year": 1845,
        "events": [],
        "works": [
            {"title": "英国工人阶级状况（恩格斯）", "year": 1845, "kind": "著作", "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
        ],
        "worldContext": [],
    },
    {
        "person": "engels", "year": 1878,
        "events": [
            {"text": "9 月 12 日与莉希·白恩士结婚。", "source": "S1", "confidence": "high", "license": "DBPEDIA-BYSA"},
        ],
        "works": [], "worldContext": [],
    },
    {
        "person": "engels", "year": 1895,
        "events": [
            {"text": "8 月 5 日卒于伦敦。", "source": "S1", "confidence": "high", "license": "DBPEDIA-BYSA"},
        ],
        "works": [], "worldContext": [],
    },
]

# 概念地图节点：id / label / firstYear / work / excerpt / prev / next / source / license
# excerpt 为 null 表示公版/译文摘录未取到（对应条目入 unresolved）；prev/next 为概念 id。
CONCEPT_SEED = [
    {"id": "alienation", "label": "异化劳动", "firstYear": 1844, "work": "1844 年经济学哲学手稿",
     "excerpt": "劳动所生产的对象，即劳动的产品，作为一种异己的存在物，作为不依赖于生产者的力量，同劳动相对立。",
     "prev": [], "next": ["private-property", "practice"], "source": "S2b", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "private-property", "label": "私有财产", "firstYear": 1844, "work": "1844 年经济学哲学手稿",
     "excerpt": "共产主义是私有财产即人的自我异化的积极的扬弃，因而是通过人并且为了人而对人的本质的真正占有。",
     "prev": ["alienation"], "next": ["commodity"], "source": "S2b", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "practice", "label": "实践", "firstYear": 1845, "work": "关于费尔巴哈的提纲",
     "excerpt": "哲学家们只是用不同的方式解释世界，问题在于改变世界。",
     "prev": ["alienation"], "next": ["historical-materialism"], "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "historical-materialism", "label": "历史唯物主义（唯物史观）", "firstYear": 1859, "work": "政治经济学批判·序言",
     "excerpt": "不是人们的意识决定人们的存在，相反，是人们的社会存在决定人们的意识。",
     "prev": ["practice", "dialectical-materialism", "social-formations", "origin-family-state"],
     "next": ["class-conflict", "scientific-socialism", "false-consciousness"],
     "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "class-conflict", "label": "阶级斗争", "firstYear": 1848, "work": "共产党宣言",
     "excerpt": "至今一切社会的历史都是阶级斗争的历史。",
     "prev": ["historical-materialism", "false-consciousness", "three-classes"], "next": ["proletariat"],
     "source": "S2c", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "proletariat", "label": "无产阶级", "firstYear": 1848, "work": "共产党宣言",
     "excerpt": "资产阶级不仅锻造了置自身于死地的武器；它还产生了将要运用这种武器的人——现代的工人，即无产者。",
     "prev": ["class-conflict"], "next": ["communism"], "source": "S2c", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "communism", "label": "共产主义", "firstYear": 1848, "work": "共产党宣言",
     "excerpt": "共产党人可以把自己的理论概括为一句话：消灭私有制。",
     "prev": ["proletariat", "lower-higher-stage"], "next": [], "source": "S2c", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "scientific-socialism", "label": "科学社会主义", "firstYear": 1880, "work": "社会主义从空想到科学的发展",
     "excerpt": "唯物主义历史观和通过剩余价值揭开资本主义生产的秘密——这两个伟大的发现，使社会主义变成了科学。",
     "prev": ["utopian-socialism", "historical-materialism", "authority"], "next": [],
     "source": "S2c", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "utopian-socialism", "label": "空想社会主义", "firstYear": 1880, "work": "社会主义从空想到科学的发展",
     "excerpt": "空想社会主义者（圣西门、傅立叶、欧文）揭露了资本主义社会的弊端，但还没有找到实现社会主义的社会力量，他们的学说带有空想的性质。",
     "prev": [], "next": ["scientific-socialism"], "source": "S2c", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "commodity", "label": "商品", "firstYear": 1867, "work": "资本论·第一卷",
     "excerpt": "资本主义生产方式占统治地位的社会的财富，表现为“庞大的商品堆积”，单个的商品表现为这种财富的元素形式。",
     "prev": ["private-property"], "next": ["commodity-duality", "labor-power"],
     "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "commodity-duality", "label": "商品二因素", "firstYear": 1867, "work": "资本论·第一卷",
     "excerpt": "物的有用性使物成为使用价值。",
     "prev": ["commodity"], "next": ["labor-duality"], "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "labor-duality", "label": "劳动二重性", "firstYear": 1867, "work": "资本论·第一卷",
     "excerpt": "一切劳动，从一方面看，是人类劳动力在生理学意义上的耗费；作为相同的或抽象的人类劳动，它形成商品价值。一切劳动，从另一方面看，是人类劳动力在特殊的有一定目的的形式上的耗费；作为具体的有用劳动，它生产使用价值。",
     "prev": ["commodity-duality"], "next": ["value-form"], "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "value-form", "label": "价值形式", "firstYear": 1867, "work": "资本论·第一卷",
     "excerpt": "商品形式的奥秘不过在于：商品形式在人们面前把人们本身劳动的社会性质反映成劳动产品本身的物的性质，从而把生产者同总劳动的社会关系反映成存在于生产者之外的物与物之间的社会关系。",
     "prev": ["labor-duality"], "next": ["money-capital"], "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "money-capital", "label": "货币转化为资本", "firstYear": 1867, "work": "资本论·第一卷",
     "excerpt": "商品流通是资本的起点。",
     "prev": ["value-form"], "next": ["surplus-value"], "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "surplus-value", "label": "剩余价值", "firstYear": 1867, "work": "资本论·第一卷",
     "excerpt": "剩余价值的生产是资本主义生产的直接目的和决定性动机。",
     "prev": ["money-capital"], "next": ["absolute-surplus-value", "relative-surplus-value", "exploitation"],
     "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "absolute-surplus-value", "label": "绝对剩余价值", "firstYear": 1867, "work": "资本论·第一卷",
     "excerpt": "我把通过延长工作日而生产的剩余价值，叫做绝对剩余价值。",
     "prev": ["surplus-value"], "next": ["exploitation"], "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "relative-surplus-value", "label": "相对剩余价值", "firstYear": 1867, "work": "资本论·第一卷",
     "excerpt": "我把通过缩短必要劳动时间、相应地改变工作日的两个组成部分的量的比例而生产的剩余价值，叫做相对剩余价值。",
     "prev": ["surplus-value"], "next": ["exploitation"], "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "exploitation", "label": "剥削（劳动力受剥削）", "firstYear": 1867, "work": "资本论·第一卷",
     "excerpt": "劳动力是一种商品，但它是一种特殊的商品：它的使用价值本身具有成为价值源泉的独特属性。",
     "prev": ["surplus-value", "absolute-surplus-value", "relative-surplus-value", "labor-power"],
     "next": ["profit-rate-fall", "primitive-accumulation"], "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "primitive-accumulation", "label": "所谓原始积累", "firstYear": 1867, "work": "资本论·第一卷",
     "excerpt": "资本的原始积累，即资本的历史起源，意味着直接生产者的被剥夺，即以自己劳动为基础的私有制的解体。",
     "prev": ["exploitation"], "next": [], "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "social-formations", "label": "三大社会形态", "firstYear": 1857, "work": "1857—1858 年经济学手稿",
     "excerpt": "人的依赖关系（起初完全是自然发生的），是最初的社会形式；以物的依赖性为基础的人的独立性，是第二大形式；建立在个人全面发展和他们共同的、社会的生产能力成为从属于他们的社会财富这一基础上的自由个性，是第三个阶段。",
     "prev": [], "next": ["historical-materialism"], "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "three-classes", "label": "现代社会三大阶级", "firstYear": 1894, "work": "资本论·第三卷",
     "excerpt": "单纯劳动力的所有者、资本的所有者和土地的所有者，他们各自的收入源泉是工资、利润和地租，也就是说，雇佣工人、资本家和土地所有者，形成建立在资本主义生产方式基础上的现代社会的三大阶级。",
     "prev": ["trinity-formula"], "next": ["class-conflict"], "source": "S2b", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "ground-rent", "label": "地租（级差地租与绝对地租）", "firstYear": 1894, "work": "资本论·第三卷",
     "excerpt": "在分析地租时，我们首先要从下面这个前提出发：支付这种地租的产品，也就是有一部分剩余价值、因而有一部分总价格转化为地租的产品。",
     "prev": ["profit-rate-fall"], "next": ["trinity-formula"], "source": "S2b", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "profit-rate-fall", "label": "利润率趋向下降", "firstYear": 1894, "work": "资本论·第三卷",
     "excerpt": "资本主义生产，随着可变资本同不变资本相比的日益减少，使总资本的有机构成不断提高，由此产生的直接结果是：在劳动剥削程度不变甚至提高的情况下，剩余价值率会表现为一个不断下降的一般利润率。",
     "prev": ["exploitation"], "next": ["ground-rent"], "source": "S2b", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "trinity-formula", "label": "三位一体公式", "firstYear": 1894, "work": "资本论·第三卷",
     "excerpt": "资本-利润（企业主收入加上利息），土地-地租，劳动-工资，这就是把社会生产过程的一切秘密都包括在内的三位一体的公式。",
     "prev": ["ground-rent"], "next": ["three-classes"], "source": "S2b", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "transition-period", "label": "过渡时期", "firstYear": 1875, "work": "哥达纲领批判",
     "excerpt": "在资本主义社会和共产主义社会之间，有一个从前者变为后者的革命转变时期。同这个时期相适应的也有一个政治上的过渡时期，这个时期的国家只能是无产阶级的革命专政。",
     "prev": [], "next": ["lower-higher-stage"], "source": "S2c", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "lower-higher-stage", "label": "共产主义两阶段", "firstYear": 1875, "work": "哥达纲领批判",
     "excerpt": "在共产主义社会高级阶段，在迫使个人奴隶般地服从分工的情形已经消失，从而脑力劳动和体力劳动的对立也随之消失之后，社会才能在自己的旗帜上写上：各尽所能，按需分配！",
     "prev": ["transition-period"], "next": ["communism"], "source": "S2c", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "authority", "label": "权威", "firstYear": 1873, "work": "论权威",
     "excerpt": "权威与自治是相对的东西，它们的应用范围是随着社会发展阶段的不同而改变的。",
     "prev": [], "next": ["scientific-socialism"], "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "origin-family-state", "label": "家庭与国家起源", "firstYear": 1884, "work": "家庭、私有制和国家的起源",
     "excerpt": "国家是社会在一定发展阶段上的产物；国家是表示：这个社会陷入了不可解决的自我矛盾，分裂为不可调和的对立面而又无力摆脱这些对立面。",
     "prev": [], "next": ["historical-materialism"], "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "labor-human", "label": "劳动在从猿到人转变", "firstYear": 1876, "work": "劳动在从猿到人转变过程中的作用",
     "excerpt": "劳动创造了人本身。",
     "prev": [], "next": ["dialectical-materialism"], "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "dialectical-materialism", "label": "辩证唯物主义", "firstYear": 1878, "work": "反杜林论",
     "excerpt": "世界的真正的统一性在于它的物质性，而这种物质性不是由魔术师的三两句话所证明的，而是由哲学和自然科学的长期的和持续的发展所证明的。",
     "prev": ["labor-human"], "next": ["historical-materialism"], "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "false-consciousness", "label": "虚假意识", "firstYear": 1846, "work": "德意志意识形态",
     "excerpt": "统治阶级的思想在每一时代都是占统治地位的思想。",
     "prev": ["historical-materialism"], "next": ["class-conflict"], "source": "S2c", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "labor-power", "label": "劳动力", "firstYear": 1865, "work": "工资、价格和利润",
     "excerpt": "工人出卖的不是他的劳动，而是他的劳动力。",
     "prev": ["commodity"], "next": ["exploitation"], "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
]

# 全球行迹：person / place / lat / lng / fromYear / toYear / source / license
# 坐标为 null 表示未取到坐标（脚本跳过不画断线，计数上报）；年份为 null 表示起止年待核。
ROUTE_SEED = [
    # 马克思
    {"person": "marx", "place": "特里尔", "lat": 49.7567, "lng": 6.6414,
     "fromYear": 1818, "toYear": None, "source": "S1", "license": "DBPEDIA-BYSA"},
    {"person": "marx", "place": "波恩", "lat": None, "lng": None,
     "fromYear": None, "toYear": None, "source": "S1", "license": "DBPEDIA-BYSA"},
    {"person": "marx", "place": "柏林", "lat": 52.5200, "lng": 13.4050,
     "fromYear": None, "toYear": None, "source": "S1", "license": "DBPEDIA-BYSA"},
    {"person": "marx", "place": "耶拿", "lat": 50.9272, "lng": 11.5861,
     "fromYear": None, "toYear": None, "source": "S1", "license": "DBPEDIA-BYSA"},
    {"person": "marx", "place": "巴黎", "lat": 48.86, "lng": 2.35,
     "fromYear": 1843, "toYear": None, "source": "S3", "license": "GEO-FACT"},
    {"person": "marx", "place": "布鲁塞尔", "lat": 50.8467, "lng": 4.3525,
     "fromYear": 1845, "toYear": None, "source": "S1", "license": "DBPEDIA-BYSA"},
    {"person": "marx", "place": "科隆", "lat": 50.9364, "lng": 6.9528,
     "fromYear": None, "toYear": None, "source": "S4", "license": "SPEC-ANCHOR"},
    {"person": "marx", "place": "伦敦", "lat": 51.5072, "lng": -0.1275,
     "fromYear": 1849, "toYear": 1883, "source": "S1", "license": "DBPEDIA-BYSA"},
    {"person": "marx", "place": "卡尔斯巴德", "lat": 50.2306, "lng": 12.8725,
     "fromYear": None, "toYear": None, "source": "S1", "license": "DBPEDIA-BYSA"},
    # 恩格斯
    {"person": "engels", "place": "巴门（今伍珀塔尔）", "lat": 51.2667, "lng": 7.1833,
     "fromYear": 1820, "toYear": None, "source": "S1", "license": "DBPEDIA-BYSA"},
    {"person": "engels", "place": "不来梅", "lat": 53.0758, "lng": 8.8072,
     "fromYear": None, "toYear": None, "source": "S1", "license": "DBPEDIA-BYSA"},
    {"person": "engels", "place": "柏林", "lat": 52.5200, "lng": 13.4050,
     "fromYear": None, "toYear": None, "source": "S1", "license": "DBPEDIA-BYSA"},
    {"person": "engels", "place": "曼彻斯特", "lat": 53.4790, "lng": -2.2452,
     "fromYear": None, "toYear": None, "source": "S1", "license": "DBPEDIA-BYSA"},
    {"person": "engels", "place": "巴黎", "lat": 48.86, "lng": 2.35,
     "fromYear": None, "toYear": None, "source": "S4", "license": "SPEC-ANCHOR"},
    {"person": "engels", "place": "布鲁塞尔", "lat": 50.8467, "lng": 4.3525,
     "fromYear": None, "toYear": None, "source": "S4", "license": "SPEC-ANCHOR"},
    {"person": "engels", "place": "伦敦", "lat": 51.5072, "lng": -0.1275,
     "fromYear": None, "toYear": 1895, "source": "S1", "license": "DBPEDIA-BYSA"},
]

# 未解清单：kind / anchor / reason / source / confidence
# kind: event / work / concept-excerpt / route-coord / route-year / world-context / translation-license
UNRESOLVED_SEED = [
    {"kind": "event", "anchor": "1819—1835 早年逐年事件", "reason": "公版/MIA/Wikidata 直连均不可达，无回源事实；1835 年中学毕业等条目未取得可核验出处，不凭记忆补", "source": "S1（DBpedia 无逐年早年事件）", "confidence": "low"},
    {"kind": "event", "anchor": "1837—1840 柏林大学时期事件", "reason": "同上，逐年事件无可达出处", "source": "S1", "confidence": "low"},
    {"kind": "event", "anchor": "1842 莱茵报时期", "reason": "任职与撰稿经过无可达出处核实", "source": "S1", "confidence": "low"},
    {"kind": "event", "anchor": "1844 巴黎日常事件", "reason": "除手稿/起义锚点外的逐日经过无出处", "source": "S4", "confidence": "low"},
    {"kind": "event", "anchor": "1845 迁居布鲁塞尔经过", "reason": "迁居日期与路线无可达出处核实", "source": "S1", "confidence": "low"},
    {"kind": "event", "anchor": "1847 共产主义者同盟大会", "reason": "大会日期与代表名单无可达出处", "source": "S1", "confidence": "low"},
    {"kind": "event", "anchor": "1848 革命年逐日事件", "reason": "革命期间行踪无可达出处；DBpedia 仅存 1848 革命类别链接", "source": "S1", "confidence": "low"},
    {"kind": "event", "anchor": "1849 被逐与赴伦敦经过", "reason": "离境时间与路线无可达出处", "source": "S1", "confidence": "low"},
    {"kind": "event", "anchor": "1850—1856 伦敦流亡日常/撰稿年表", "reason": "除 1851—1856 迪恩街寓居外，逐年经历无出处", "source": "S1", "confidence": "low"},
    {"kind": "event", "anchor": "1857—1863 著述年表", "reason": "报刊撰稿与手稿进度无可达出处", "source": "S1", "confidence": "low"},
    {"kind": "event", "anchor": "1864 国际工人协会成立", "reason": "DBpedia 仅列政党归属，成立年份(1864)未在可达结构化字段中核到；关键年 1864 条目待补", "source": "S1", "confidence": "low"},
    {"kind": "event", "anchor": "1867 资本论第一卷出版事件", "reason": "出版日期与发行经过无可达出处（著作年表已落 1867）", "source": "S2a", "confidence": "low"},
    {"kind": "event", "anchor": "1871 巴黎公社参与经过", "reason": "个人在公社期间的活动无可达出处核实（著作《法兰西内战》已落）", "source": "S2a", "confidence": "low"},
    {"kind": "event", "anchor": "1872 海牙代表大会", "reason": "行踪与发言无可达出处", "source": "S1", "confidence": "low"},
    {"kind": "event", "anchor": "1882 最后旅行", "reason": "疗养行程无可达出处", "source": "S1", "confidence": "low"},
    {"kind": "event", "anchor": "恩格斯 1821—1841 早年/求学事件", "reason": "逐年事件无可达出处", "source": "S1", "confidence": "low"},
    {"kind": "event", "anchor": "恩格斯 不来梅/曼彻斯特居留年份", "reason": "起止年份未在可达字段中核到", "source": "S1", "confidence": "low"},
    {"kind": "world-context", "anchor": "1818—1895 逐年同期世界史", "reason": "世界史条目无可达公版/CC0 源；worldContext 数组本轮留空，待公版编年史接入后补", "source": "—", "confidence": "low"},
    {"kind": "concept-excerpt", "anchor": "全部概念的原著德/英公版原文摘录", "reason": "MIA/Wikisource/PG/Archive 均不可达，未取到公版原文；当前摘录为中文选读件译文，已标译本", "source": "S2a/S2b/S2c", "confidence": "low"},
    {"kind": "route-coord", "anchor": "波恩（马克思）", "reason": "DBpedia 实体无坐标谓词；仓内地名表未收录；坐标留 null，渲染侧跳过不画断线", "source": "S1", "confidence": "low"},
    {"kind": "route-year", "anchor": "科隆/卡尔斯巴德/不来梅/曼彻斯特/巴黎(恩格斯)/布鲁塞尔(恩格斯) 起止年份", "reason": "居留起止年无可达出处核到；fromYear/toYear 留 null", "source": "S1/S4", "confidence": "low"},
    {"kind": "translation-license", "anchor": "编译局/人民出版社通行译本版权状态", "reason": "译本版权归属与授权范围待法务复核；本轮以 TRANSLATION-CPC-PENDING 标注，开源包禁入", "source": "—", "confidence": "low"},
    {"kind": "work", "anchor": "政治经济学批判大纲（1844，署名存疑）", "reason": "仓内选读件署名为马克思，通行考订为恩格斯 1844 年著作；署名歧义未核清前不入库", "source": "S2a", "confidence": "low"},
    {"kind": "work", "anchor": "《英国工人阶级状况》出版年 1844/1845 分歧", "reason": "DBpedia 链接标 1844，仓内选读件标 1845；年份分歧未核清前按选读件 1845 落，分歧记入待核", "source": "S1/S2a", "confidence": "low"},
]


# =========================================================================== #
# 校验与产物生成
# =========================================================================== #

def _sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def _require_source(record, errs, where):
    src = str(record.get("source", "")).strip()
    if not src:
        errs.append(f"{where}: 缺 source 出处字段")
    elif src not in SOURCES:
        errs.append(f"{where}: source {src!r} 未在 sources.md 登记")
    lic = str(record.get("license", "")).strip()
    if not lic:
        errs.append(f"{where}: 缺 license 许可字段")
    elif lic not in LICENSES:
        errs.append(f"{where}: license {lic!r} 未在许可分层登记")


def _valid_year(y, errs, where):
    if y is None:
        return True
    if not isinstance(y, int) or not (YEAR_LO <= y <= YEAR_HI):
        errs.append(f"{where}: 年份 {y!r} 越界（{YEAR_LO}-{YEAR_HI}）")
        return False
    return True


def _valid_coord(lat, lng, errs, where):
    if lat is None and lng is None:
        return None  # 缺坐标：跳过，计数上报，不画断线
    if not isinstance(lat, (int, float)) or not isinstance(lng, (int, float)):
        errs.append(f"{where}: 坐标类型非法 lat={lat!r} lng={lng!r}")
        return False
    if not (-90.0 <= lat <= 90.0) or not (-180.0 <= lng <= 180.0):
        errs.append(f"{where}: 坐标越界 lat={lat} lng={lng}")
        return False
    return True


def build_timeline():
    """组装时间轴；age 由脚本计算。"""
    entries = []
    for row in TIMELINE_SEED:
        if row["person"] not in BIRTH_YEAR:
            raise ValueError(f"非法 person: {row['person']}")
        age = row["year"] - BIRTH_YEAR[row["person"]]
        entry = {
            "person": row["person"],
            "year": row["year"],
            "age": age,
            "events": row["events"],
            "works": row["works"],
            "worldContext": row.get("worldContext", []),
        }
        entries.append(entry)
    return {
        "schemaVersion": 1,
        "topic": "marx",
        "layer": "timeline",
        "note": "生平时间轴 + 著作年表；age 为脚本按生年计算；事件/著作逐条带来源与许可；同期世界史本轮留空（见 unresolved）。",
        "persons": {p: {"birthYear": BIRTH_YEAR[p], "deathYear": (1883 if p == "marx" else 1895)} for p in BIRTH_YEAR},
        "entries": entries,
    }


def check_timeline(doc, errs):
    entries = doc["entries"]
    years = set()
    event_count = 0
    work_count = 0
    license_tally = {}
    for e in entries:
        where = f"timeline/{e['person']}/{e['year']}"
        if not _valid_year(e["year"], errs, where):
            continue
        years.add(e["year"])
        if not isinstance(e.get("age"), int) or e["age"] != e["year"] - BIRTH_YEAR[e["person"]]:
            errs.append(f"{where}: age 非脚本计算值")
        for ev in e["events"]:
            event_count += 1
            _require_source(ev, errs, where + ".event")
            if ev.get("confidence") not in ALLOWED_CONFIDENCE:
                errs.append(f"{where}.event: confidence 非法 {ev.get('confidence')!r}")
            license_tally[ev["license"]] = license_tally.get(ev["license"], 0) + 1
        for w in e["works"]:
            work_count += 1
            where_w = where + ".work/" + w.get("title", "?")
            _require_source(w, errs, where_w)
            if w.get("kind") not in ALLOWED_KIND:
                errs.append(f"{where_w}: kind 非法 {w.get('kind')!r}")
            _valid_year(w.get("year"), errs, where_w)
            license_tally[w["license"]] = license_tally.get(w["license"], 0) + 1
    # 关键年必须有条目
    present = {e["year"] for e in entries}
    for ky in KEY_YEARS:
        if ky not in present:
            errs.append(f"关键年 {ky} 无条目（见 unresolved）")
    if len(years) < MIN_YEARS:
        errs.append(f"时间轴覆盖年份 {len(years)} 低于下限 {MIN_YEARS}（赤字 {MIN_YEARS - len(years)} 年）")
    return entries, years, event_count, work_count, license_tally


def build_concepts():
    return {
        "schemaVersion": 1,
        "topic": "marx",
        "layer": "concepts",
        "note": "概念地图力导向节点；prev/next 为概念 id 链；excerpt 为 null 表示摘录待补（见 unresolved）。",
        "concepts": CONCEPT_SEED,
    }


def check_concepts(doc, errs):
    concepts = doc["concepts"]
    ids = {c["id"] for c in concepts}
    license_tally = {}
    seen_ids = set()
    if len(concepts) < MIN_CONCEPTS:
        errs.append(f"概念数 {len(concepts)} 低于下限 {MIN_CONCEPTS}")
    for c in concepts:
        where = f"concepts/{c['id']}"
        if c["id"] in seen_ids:
            errs.append(f"{where}: id 重复")
        seen_ids.add(c["id"])
        _require_source(c, errs, where)
        license_tally[c["license"]] = license_tally.get(c["license"], 0) + 1
        if not isinstance(c.get("firstYear"), int) or not (YEAR_LO <= c["firstYear"] <= YEAR_HI):
            errs.append(f"{where}: firstYear 越界 {c.get('firstYear')!r}")
        for ref in c.get("prev", []) + c.get("next", []):
            if ref not in ids:
                errs.append(f"{where}: 悬空概念 id {ref!r}")
        if not c.get("prev") and not c.get("next"):
            errs.append(f"{where}: 孤立概念（prev/next 两端皆空）")
        if c.get("excerpt") is not None and not str(c["excerpt"]).strip():
            errs.append(f"{where}: excerpt 为空串；无摘录应置 null")
    # 双向一致性：A.prev 含 B ⇔ B.next 含 A
    by_id = {c["id"]: c for c in concepts}
    for c in concepts:
        for p in c.get("prev", []):
            if c["id"] not in by_id[p].get("next", []):
                errs.append(f"{c['id']}.prev 指向 {p}，但 {p}.next 未回链")
        for n in c.get("next", []):
            if c["id"] not in by_id[n].get("prev", []):
                errs.append(f"{c['id']}.next 指向 {n}，但 {n}.prev 未回链")
    return concepts, license_tally


def build_routes():
    return {
        "schemaVersion": 1,
        "topic": "marx",
        "layer": "routes",
        "note": "全球行迹；马克思暖金实线 / 恩格斯铜虚线；巴黎·布鲁塞尔·伦敦为同名交汇点（脚本按同名地点自动判）；坐标 null 跳过不画断线。",
        "routes": ROUTE_SEED,
    }


def check_routes(doc, errs):
    routes = doc["routes"]
    license_tally = {}
    per_person = {"marx": 0, "engels": 0}
    valid_coord = {"marx": 0, "engels": 0}
    places_by_person = {"marx": set(), "engels": set()}
    for r in routes:
        where = f"routes/{r['person']}/{r['place']}"
        if r["person"] not in per_person:
            errs.append(f"{where}: person 非法 {r['person']!r}")
            continue
        _require_source(r, errs, where)
        license_tally[r["license"]] = license_tally.get(r["license"], 0) + 1
        per_person[r["person"]] += 1
        ok = _valid_coord(r.get("lat"), r.get("lng"), errs, where)
        if ok is True:
            valid_coord[r["person"]] += 1
        places_by_person[r["person"]].add(r["place"])
        _valid_year(r.get("fromYear"), errs, where + ".fromYear")
        _valid_year(r.get("toYear"), errs, where + ".toYear")
    if valid_coord["marx"] < MIN_MARX_ROUTES:
        errs.append(f"马克思有效坐标行迹 {valid_coord['marx']} 低于下限 {MIN_MARX_ROUTES}")
    if valid_coord["engels"] < MIN_ENGELS_ROUTES:
        errs.append(f"恩格斯有效坐标行迹 {valid_coord['engels']} 低于下限 {MIN_ENGELS_ROUTES}")
    cross = places_by_person["marx"] & places_by_person["engels"]
    for expected in ["巴黎", "布鲁塞尔", "伦敦"]:
        if expected not in cross:
            errs.append(f"交汇点 {expected} 未在两人行迹中同时出现")
    return routes, license_tally, sorted(cross)


def build_unresolved_rows():
    return UNRESOLVED_SEED


def build_sources_md(unresolved_count: int) -> str:
    lines = [
        "# 马克思（D18）条目数据 · 来源与许可说明",
        "",
        "> 合规口径（备案 :955-961 逐字）：「Marx/Engels 著作公版 + 中文译本（中央编译局）+ Marxists Internet Archive + Wikidata（CC0）+ Wikipedia（CC BY-SA 标注）」；",
        "> 「只用公开出版物 + 公版信息 + 标注出处，不用内部/涉密数据」。",
        "> 取用日期：2026-12-02。取源快照：`data_scripts/_cache/marx-20261202/`。",
        "",
        "## 一、登记来源（每条 data 的 source 字段均可回此表）",
        "",
    ]
    for sid, s in SOURCES.items():
        lic = LICENSES[s["license"]]
        lines += [
            f"### 源 {sid}：{s['name']}",
            f"- 许可：`{s['license']}` —— {lic['full']}",
            f"- 开源包收录：{'允许' if lic['openPackage'] else '禁入（编译局/人民出版社译本与 BY-SA 事实不进 luowen-data）'}",
            f"- 取用日期：{s['retrieved']}",
            f"- 出处/URL：{s['url']}",
            f"- 取用范围：{s['scope']}",
        ]
        if s.get("cache"):
            lines.append(f"- 仓内快照：{s['cache']}")
        lines.append("")
    lines += [
        "## 二、未取到的源（本轮不可达，相关条目已入 unresolved）",
        "",
        "| 源 | 状态 | 拟取用范围 |",
        "| --- | --- | --- |",
        "| Marxists Internet Archive（marxists.org） | 不可达（000） | 公版原文与英译对照 |",
        "| Wikidata（wikidata.org） | 不可达（000） | CC0 事实层 |",
        "| Wikisource | 不可达（000） | 原著德/英公版文本 |",
        "| Project Gutenberg | 阻断（503） | 公版原文 |",
        "| Archive.org | 不可达（000） | 公版存档 |",
        "| QLever 镜像（qlever.dev） | 实体陈旧/Q 号错位，弃用 | — |",
        "",
        "## 三、许可分层统计",
        "",
        "逐条 license 分布见 `topic_marx_manifest.json` 的 `licenseDistribution`。",
        "",
        f"## 四、未解清单",
        "",
        f"共 {unresolved_count} 条，逐条见 `marx_unresolved.tsv`；取不到的条目不入库、不凭记忆补。",
        "",
    ]
    return "\n".join(lines)


def write_tsv(rows) -> str:
    header = ["kind", "anchor", "reason", "source", "confidence"]
    out = ["\t".join(header)]
    for r in rows:
        out.append("\t".join(str(r[h]) for h in header))
    return "\n".join(out) + "\n"


# ── 清单 ──────────────────────────────────────────────────────────────────

def _file_rows(name: str, payload) -> int:
    if name == "timeline.json":
        return len(payload["entries"])
    if name == "concepts.json":
        return len(payload["concepts"])
    if name == "routes.json":
        return len(payload["routes"])
    if name.endswith(".tsv") or name.endswith(".md"):
        return sum(1 for line in payload.splitlines() if line.strip() and not line.startswith("#"))
    return 0


def build_manifest(docs, counts, license_dist, cross_points, validation) -> dict:
    files = []
    for name in DATA_FILES:
        path = os.path.join(MARX_DIR, name)
        with open(path, "rb") as f:
            data = f.read()
        payload = docs.get(name)
        files.append({
            "path": f"app/src/main/assets/topics/marx/{name}",
            "rows": _file_rows(name, payload),
            "bytes": len(data),
            "sha256": _sha256_bytes(data),
        })
    return {
        "schemaVersion": 1,
        "topic": "marx",
        "lastUpdated": date.today().isoformat(),
        "counts": counts,
        "licenseDistribution": license_dist,
        "crossPoints": cross_points,
        "validation": validation,
        "files": files,
    }


def scan_data():
    errs: list[str] = []
    docs = {}
    tl = build_timeline()
    cp = build_concepts()
    rt = build_routes()
    un = build_unresolved_rows()

    _, years, ev_n, wk_n, tl_lic = check_timeline(tl, errs)
    concepts, cp_lic = check_concepts(cp, errs)
    routes, rt_lic, cross = check_routes(rt, errs)

    docs["timeline.json"] = tl
    docs["concepts.json"] = cp
    docs["routes.json"] = rt
    docs["marx_unresolved.tsv"] = write_tsv(un)
    docs["sources.md"] = build_sources_md(len(un))

    license_dist = {}
    for tally in (tl_lic, cp_lic, rt_lic):
        for k, v in tally.items():
            license_dist[k] = license_dist.get(k, 0) + v

    counts = {
        "years": len(years),
        "events": ev_n,
        "works": wk_n,
        "concepts": len(concepts),
        "routes": len(routes),
        "unresolved": len(un),
        "crossPoints": cross,
    }
    return docs, errs, counts, license_dist


def manifest_on_disk():
    path = os.path.join(MARX_DIR, MANIFEST_NAME)
    if not os.path.exists(path):
        return None
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)


def compare_manifest(on_disk, built, errs):
    if on_disk is None:
        errs.append("清单 topic_marx_manifest.json 不存在（先跑 --update）")
        return
    if on_disk.get("counts") != built["counts"]:
        errs.append(f"清单 counts 不一致：磁盘 {on_disk.get('counts')} / 实算 {built['counts']}")
    disk_files = {f["path"]: f for f in on_disk.get("files", [])}
    for row in built["files"]:
        d = disk_files.get(row["path"])
        if d is None:
            errs.append(f"清单缺文件条目 {row['path']}")
            continue
        for key in ("rows", "bytes", "sha256"):
            if d.get(key) != row[key]:
                errs.append(f"清单 {row['path']} {key} 不一致：磁盘 {d.get(key)} / 实算 {row[key]}")


def write_products(docs):
    os.makedirs(MARX_DIR, exist_ok=True)
    for name in DATA_FILES:
        path = os.path.join(MARX_DIR, name)
        payload = docs[name]
        if name.endswith(".json"):
            with open(path, "w", encoding="utf-8") as f:
                json.dump(payload, f, ensure_ascii=False, indent=1)
                f.write("\n")
        else:
            with open(path, "w", encoding="utf-8") as f:
                f.write(payload)


def main() -> int:
    parser = argparse.ArgumentParser(description="D-09 马克思条目数据构建与校验")
    parser.add_argument("--check", action="store_true", help="只校验并比对清单，不写文件")
    args = parser.parse_args()

    docs, errs, counts, license_dist = scan_data()
    validation = {"ok": not errs, "errors": errs}

    if not args.check:
        # --update：产物先落盘（代码槽永不空），清单带 validation 区分标记；
        # 校验赤字仍写盘，供接续补源，不静默掩盖。
        os.makedirs(MARX_DIR, exist_ok=True)
        write_products(docs)
        built = build_manifest(docs, counts, license_dist, counts["crossPoints"], validation)
        with open(os.path.join(MARX_DIR, MANIFEST_NAME), "w", encoding="utf-8") as f:
            json.dump(built, f, ensure_ascii=False, indent=1)
            f.write("\n")
        if errs:
            for e in errs:
                print("ERR: " + e)
            print(f"MARX-DATA: FAIL（年份 {counts['years']} / 事件 {counts['events']} / 著作 {counts['works']} / 概念 {counts['concepts']} / 行迹 {counts['routes']}；{len(errs)} 项未过，产物已落盘并在清单标记）")
            return 1
        print(f"MARX-DATA: OK（年份 {counts['years']} / 事件 {counts['events']} / 著作 {counts['works']} / 概念 {counts['concepts']} / 行迹 {counts['routes']}）")
        return 0

    built = build_manifest(docs, counts, license_dist, counts["crossPoints"], validation)
    compare_manifest(manifest_on_disk(), built, errs)
    if errs:
        for e in errs:
            print("ERR: " + e)
        print(f"MARX-DATA: FAIL（年份 {counts['years']} / 事件 {counts['events']} / 著作 {counts['works']} / 概念 {counts['concepts']} / 行迹 {counts['routes']}；{len(errs)} 项未过）")
        return 1
    print(f"MARX-DATA: OK（年份 {counts['years']} / 事件 {counts['events']} / 著作 {counts['works']} / 概念 {counts['concepts']} / 行迹 {counts['routes']}）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
