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
  - 纯标准库；不联网（取源结果已快照到 data_scripts/_cache/marx-<日期>/）；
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
import re
import sys
from datetime import date
from pathlib import Path

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MARX_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "topics", "marx")
CACHE_ROOT = os.path.join(REPO_ROOT, "data_scripts", "_cache")
MARX_PREFIX = "marx"
# 输出目录日期单点：--date > LEGADO_DATA_DATE > 今天；目录名 marx-<YYYYMMDD>，
# 不在代码里写死日历日。CACHE_DIR 由 main() 懒解析回填，导入期不 glob、不落目录。
CACHE_DIR: str | None = None
MANIFEST_NAME = "topic_marx_manifest.json"


def _resolve_data_date(cli_date: str | None) -> str:
    """解析快照目录日期后缀 YYYYMMDD：--date > 环境变量 LEGADO_DATA_DATE > 今天。

    非法输入硬报错退出码 2，不用默认值静默顶替。
    """
    raw = (cli_date or os.environ.get("LEGADO_DATA_DATE") or "").strip()
    if not raw:
        raw = date.today().strftime("%Y%m%d")
    if not (raw.isdigit() and len(raw) == 8):
        print(f"MARX-DATA: FAIL 快照日期非法 {raw!r}，需 YYYYMMDD", file=sys.stderr)
        sys.exit(2)
    return raw


def _latest_snapshot(prefix: str) -> Path:
    """glob ``_cache/<prefix>-*`` 取字典序最新快照目录（后缀即落库日期）。

    一条目录都没有时硬报错退出码 2，不返回空目录、不给空表兜底；
    反例：glob 命中的非目录条目一律剔除。
    """
    cands = sorted(
        p for p in Path(CACHE_ROOT).glob(f"{prefix}-*") if p.is_dir()
    )
    if not cands:
        print(f"MARX-DATA: FAIL 未找到 {prefix}-* 离线快照目录；"
              "请先回源落马克思选读件快照，禁止空快照兜底", file=sys.stderr)
        sys.exit(2)
    return cands[-1]

# --mine-local 扫描的选读件快照（S2a/S2b/S2c）；行号锚点写进候选 source 字段
LOCAL_SOURCE_FILES = {
    "src_makesi.txt": "S2a",
    "src_cn_makesi_x.txt": "S2b",
    "src_cn_makesi_zz.txt": "S2c",
}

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
    "PUBLIC-WEB-FACT": {
        "full": "公开出版物网页事实层（人民日报/光明日报/人民周刊/中央党史和文献研究院/人民网/国家智慧教育平台/高校站点公网 PDF）；事件年份与地点为史实事实，app 侧标注出版物名、URL 与取用日期；正文与译文版权未清",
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
        "cache": "@SNAP@/dbp_persons_facts.json ; dbp_coords.json",
    },
    "S2a": {
        "name": "仓外既存选读件 makesi.txt（人民出版社通行译本选段）",
        "license": "TRANSLATION-CPC-PENDING",
        "retrieved": "2026-12-02",
        "url": "仓内快照：@SNAP@/src_makesi.txt（原文件位于并行 LlmApp 资产目录）",
        "scope": "著作篇名、原著年代、概念中文摘录；译文依据人民出版社通行译本，原著作者作品为公版",
    },
    "S2b": {
        "name": "仓外既存选读件 cn_makesi_x.txt（中央编译局通行译本选段）",
        "license": "TRANSLATION-CPC-PENDING",
        "retrieved": "2026-12-02",
        "url": "仓内快照：@SNAP@/src_cn_makesi_x.txt",
        "scope": "《1844 年经济学哲学手稿》《资本论》第二/三卷选段与章次；原著公版",
    },
    "S2c": {
        "name": "仓外既存选读件 cn_makesi_zz.txt（中央编译局通行译本选段）",
        "license": "TRANSLATION-CPC-PENDING",
        "retrieved": "2026-12-02",
        "url": "仓内快照：@SNAP@/src_cn_makesi_zz.txt",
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
    # ── R2 公开出版物网页事实层（S5a–S5l；只取年份/事件/地点事实，不复制大段正文） ──
    "S5a": {
        "name": "中国网《大咖谈马克思》（转我苏网）",
        "license": "PUBLIC-WEB-FACT",
        "retrieved": "2026-12-02",
        "url": "http://news.china.com.cn/2018-06/09/content_51881919.htm",
        "scope": "1830 入中学、1835 毕业作文、1842 为《莱茵报》撰稿、1843 初报纸被查封、1844 大纲与巴黎会面等生平节点",
    },
    "S5b": {
        "name": "人民周刊《共产主义者同盟》李志勇",
        "license": "PUBLIC-WEB-FACT",
        "retrieved": "2026-12-02",
        "url": "https://paper.people.com.cn/rmzk/html/2021-03/01/content_2036503.htm",
        "scope": "1846 通讯委员会、1847 同盟一大/二大日期、1848 年 2 月《宣言》出版",
    },
    "S5c": {
        "name": "人民日报《探寻马克思的革命足迹》冯雪珺/许立群/强薇（2018-05-03 23 版）",
        "license": "PUBLIC-WEB-FACT",
        "retrieved": "2026-12-02",
        "url": "http://world.people.com.cn/GB/n1/2018/0503/c1002-29961565.html",
        "scope": "1843 年 10 月底抵巴黎、1844 年 5 月巴黎手稿、1849 赴英、1850 年 6 月阅览证、1851—1856 迪恩街",
    },
    "S5d": {
        "name": "人民网·历史上的今天《1864 年 10 月 11 日马克思领导的第一国际在伦敦成立》",
        "license": "PUBLIC-WEB-FACT",
        "retrieved": "2026-12-02",
        "url": "http://m.people.cn/n4/2016/1011/c2771-7700467.html",
        "scope": "1864 国际工人协会成立、马克思为创始人之一；1871 公社参与；1876 国际正式宣布解散",
    },
    "S5e": {
        "name": "人民网-中国共产党新闻网《恩格斯与马克思主义》王相坤（《刊授党校》授权）",
        "license": "PUBLIC-WEB-FACT",
        "retrieved": "2026-12-02",
        "url": "http://cpc.people.com.cn/n1/2017/0425/c223633-29234332.html",
        "scope": "恩格斯 1837 辍学、1841 柏林兵役、1842 曼彻斯特、1843 底科隆首晤；1851 论坛报通讯员、1860 襄理资助、1863—1865 三卷手稿、1867 一卷出版、1884 整理遗稿、1885 二卷、1886 马克思主义定名、1894 三卷",
    },
    "S5f": {
        "name": "中华读书报/光明网《理解恩格斯：七十五载人生，八个“生活驿站”》聂锦芳（2020-11-25 13 版）",
        "license": "PUBLIC-WEB-FACT",
        "retrieved": "2026-12-02",
        "url": "https://epaper.gmw.cn/zhdsb/html/2020-11/25/nw.D110000zhdsb_20201125_1-13.htm",
        "scope": "1838 不来梅、1841 离不来梅/赴柏林、1845 布鲁塞尔、1847 工人协会、1849 流亡伯尔尼、1850 曼彻斯特、1870 迁居伦敦",
    },
    "S5g": {
        "name": "中央党史和文献研究院《马克思心中的蓝天和太阳——纪念燕妮·马克思》",
        "license": "PUBLIC-WEB-FACT",
        "retrieved": "2026-12-02",
        "url": "https://www.dswxyjy.org.cn/n1/2021/0702/c427184-32147325.html",
        "scope": "1842 年 10 月莱茵报编辑、1843 年 3 月辞职、1844 年 2 月德法年鉴两篇、1849 年 6 月初抵巴黎",
    },
    "S5h": {
        "name": "中华读书报/光明网《追寻马克思的足迹》（2019-09-11 1-07 版）",
        "license": "PUBLIC-WEB-FACT",
        "retrieved": "2026-12-02",
        "url": "https://epaper.gmw.cn/zhdsb/html/2019-09/11/nw.D110000zhdsb_20190911_1-07.htm",
        "scope": "1838 父亲去世、1850 迪恩街 64 号、1856 迁居汉普斯特德、1863—1864 莫德纳别墅、1875 梅特兰公园路 41 号",
    },
    "S5i": {
        "name": "中华读书报/光明网《马克思为什么没有完成〈资本论〉的定稿工作》（2017-09-06 1-10 版）",
        "license": "PUBLIC-WEB-FACT",
        "retrieved": "2026-12-02",
        "url": "https://epaper.gmw.cn/zhdsb/html/2017-09/06/nw.D110000zhdsb_20170906_1-10.htm",
        "scope": "1864 下—1865 春第一手稿、1868 第一章草稿、1872 二版/法文版、1877 摩尔根《古代社会》摘录、1879 科瓦列夫斯基摘录、1880—1881 最后手稿",
    },
    "S5j": {
        "name": "国家高等教育智慧教育平台 慕课《马克思大学好时光》第二章（1835.10—1841.4）",
        "license": "PUBLIC-WEB-FACT",
        "retrieved": "2026-12-02",
        "url": "https://higher.smartedu.cn/course/69052bbf5345b68214576eb3",
        "scope": "1835 年 10 月入波恩大学、1836 年 10 月转柏林大学、1837 年 4 月施特拉劳休养、1840 下半年起写博士论文",
    },
    "S5k": {
        "name": "《马克思恩格斯全集》第四十卷公网扫描 PDF（高校站点；1837《给父亲的信》）",
        "license": "PUBLIC-WEB-FACT",
        "retrieved": "2026-12-02",
        "url": "http://lkb.csnu.edu.cn/upload/history/mksy/upload/102072/upload/file/2021-08-27/1630036363333081288.pdf",
        "scope": "青年马克思 1835—1843 著作与书信编年；1837 年《给父亲的信》",
    },
    "S5l": {
        "name": "光明日报《马克思伦敦居所变迁的微历史》陆伟芳（2026-08-24 14 版，光明网转载）",
        "license": "PUBLIC-WEB-FACT",
        "retrieved": "2026-12-02",
        "url": "http://m.toutiao.com/group/7677300022504997385/",
        "scope": "1849 初切尔西安德森街、1850 年 4 月欠租被逐、1850—1856 迪恩街、1855 幼子埃德加夭折、1856 迁居肯蒂什镇",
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

# ── R2 增补锚点（2026-12-02 第二轮；只补时间轴，概念/行迹不动） ──────────────
# 每条事件均可回 S2c 选读件行号或 S5 公开出版物网页；confidence: 双源/直述=medium，
# 单源/序言追溯=low。合并时按 (person, year) 归并，事件按文本去重。
TIMELINE_R2_SEED = [
    # ── 马克思：早年与大学时期 ─────────────────────────────────────────────
    {"person": "marx", "year": 1830, "events": [
        {"text": "12 岁进入特里尔威廉中学就读。", "source": "S5a", "confidence": "medium", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1835, "events": [
        {"text": "17 岁中学毕业，作文《青年在选择职业时的考虑》表达为人类幸福而工作的志向。",
         "source": "S5a", "confidence": "medium", "license": "PUBLIC-WEB-FACT"},
        {"text": "10 月进入波恩大学法律系学习。", "source": "S5j", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1837, "events": [
        {"text": "4 月遵医嘱赴柏林郊区施特拉劳村休养。", "source": "S5j", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
        {"text": "致信父亲汇报柏林大学的学习阅读与思想演变（全集第 40 卷仅存此一封家信）。",
         "source": "S5k", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1838, "events": [
        {"text": "父亲亨利希·马克思去世；遗产由姨夫莱昂受托监管。", "source": "S5h", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1840, "events": [
        {"text": "下半年起在布鲁诺·鲍威尔建议下撰写博士论文。", "source": "S5j", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    # ── 马克思：莱茵报与巴黎时期 ───────────────────────────────────────────
    {"person": "marx", "year": 1842, "events": [
        {"text": "春起为《莱茵报》撰稿。", "source": "S5a", "confidence": "medium", "license": "PUBLIC-WEB-FACT"},
        {"text": "10 月起担任《莱茵报》编辑，撰文抨击专制制度、维护劳苦大众利益。",
         "source": "S5g", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1843, "events": [
        {"text": "3 月发表辞职声明，退出《莱茵报》。", "source": "S5g", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
        {"text": "10 月底应卢格之邀抵达巴黎，筹办《德法年鉴》。", "source": "S5c", "confidence": "medium", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1844, "events": [
        {"text": "2 月在《德法年鉴》发表《〈黑格尔法哲学批判〉导言》与《论犹太人问题》。",
         "source": "S5g", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
        {"text": "8 月底与恩格斯在巴黎摄政咖啡馆会面，结成终身合作。", "source": "S5c", "confidence": "medium", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1845, "events": [
        {"text": "2 月被法国政府驱逐，携家人迁居布鲁塞尔；恩格斯随后寄款纾困。",
         "source": "S5f", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1846, "events": [
        {"text": "初在布鲁塞尔创立共产主义通讯委员会；3 月 30 日会议批判魏特林的空想社会主义。",
         "source": "S5b", "confidence": "medium", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1847, "events": [
        {"text": "8 月与恩格斯在布鲁塞尔建立德意志工人协会。", "source": "S5f", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
        {"text": "11 月 29 日—12 月 8 日出席共产主义者同盟第二次代表大会，受委托起草《共产党宣言》。",
         "source": "S5b", "confidence": "medium", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1848, "events": [
        {"text": "2 月《共产党宣言》在伦敦出版。", "source": "S5b", "confidence": "medium", "license": "PUBLIC-WEB-FACT"},
        {"text": "春返回科隆，6 月 1 日创办《新莱茵报》并任主编。", "source": "S5f", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1849, "events": [
        {"text": "6 月初被逐后抵达巴黎；《新莱茵报》5 月 19 日停刊。", "source": "S5g", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
        {"text": "携家人赴英国，此后定居伦敦。", "source": "S5c", "confidence": "medium", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    # ── 马克思：伦敦流亡时期 ───────────────────────────────────────────────
    {"person": "marx", "year": 1850, "events": [
        {"text": "4 月因欠租家具被查封拍卖，全家被逐出切尔西住所。", "source": "S5l", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
        {"text": "6 月获大英博物馆阅览证，长期入馆研读。", "source": "S5c", "confidence": "medium", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1851, "events": [
        {"text": "8 月应邀担任《纽约每日论坛报》通讯员。", "source": "S5e", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1852, "events": [
        {"text": "10 月 4 日—11 月 12 日科隆共产党人审判案发生（《宣言》序言追溯）。",
         "source": "S2c", "confidence": "medium", "license": "TRANSLATION-CPC-PENDING"},
        {"text": "小女儿弗兰希斯卡病逝，贫病交加。", "source": "S5e", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1855, "events": [
        {"text": "8 岁幼子埃德加因营养不良与延误医治夭折。", "source": "S5l", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1856, "events": [
        {"text": "燕妮继承亲属遗产，全家由迪恩街迁居伦敦北部汉普斯特德格拉夫顿·特勒斯 46 号。",
         "source": "S5h", "confidence": "medium", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1863, "events": [
        {"text": "《资本论》第三卷手稿写于 1863—1865 年间。", "source": "S5e", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
        {"text": "《宣言》首个俄译本本年在日内瓦出版（序言追溯）。", "source": "S2c", "confidence": "low", "license": "TRANSLATION-CPC-PENDING"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1864, "events": [
        {"text": "国际工人协会（第一国际）在伦敦成立，马克思为创始人之一、实际领袖。",
         "source": "S5d", "confidence": "medium", "license": "PUBLIC-WEB-FACT"},
        {"text": "协会成立大会于 9 月 28 日在伦敦召开（《宣言》1888 年序言追溯）。",
         "source": "S2c", "confidence": "low", "license": "TRANSLATION-CPC-PENDING"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1865, "events": [
        {"text": "本年之前《资本论》三卷四册大部分初稿基本写出；第二卷第一手稿成于 1864 下半年至本年春。",
         "source": "S5i", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1866, "events": [
        {"text": "国际日内瓦代表大会宣布八小时工作日决议（《宣言》1890 年序言追溯）。",
         "source": "S2c", "confidence": "low", "license": "TRANSLATION-CPC-PENDING"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1867, "events": [
        {"text": "3 月完成《资本论》第一卷修订誊写，9 月在汉堡出版。", "source": "S5e", "confidence": "medium", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1868, "events": [
        {"text": "春撰写《资本论》第一卷第一章草稿；第二卷后续手稿陆续起草。",
         "source": "S5i", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1871, "events": [
        {"text": "国际法国支部参加并领导巴黎公社运动。", "source": "S5d", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1872, "events": [
        {"text": "6 月 24 日与恩格斯署名《宣言》伦敦序言；纽约《伍德赫尔和克拉夫林周刊》刊出英译。",
         "source": "S2c", "confidence": "low", "license": "TRANSLATION-CPC-PENDING"},
        {"text": "7 月推出《资本论》第一卷德文第二版第一分册；法文版 1872—1875 年分 9 辑 44 册推出。",
         "source": "S5i", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1874, "events": [
        {"text": "国际工人协会解散（《宣言》1888 年序言追溯；人民网记 1876 年正式宣布解散，分歧见 unresolved）。",
         "source": "S2c", "confidence": "low", "license": "TRANSLATION-CPC-PENDING"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1875, "events": [
        {"text": "迁居梅特兰公园路 41 号，为此后伦敦最后住所。", "source": "S5h", "confidence": "medium", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1876, "events": [
        {"text": "第一国际正式宣布解散。", "source": "S5d", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1877, "events": [
        {"text": "摘录评论摩尔根本年发表的《古代社会》，留下 98 页摘录、106 条批注。",
         "source": "S5i", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1879, "events": [
        {"text": "摘录评论科瓦列夫斯基《公社土地占有制，其解体的原因、进程和结果》。",
         "source": "S5i", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1882, "events": [
        {"text": "1 月 21 日与恩格斯署名《宣言》俄文版序言（查苏利奇译本，日内瓦）。",
         "source": "S2c", "confidence": "low", "license": "TRANSLATION-CPC-PENDING"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1885, "events": [
        {"text": "7 月《资本论》第二卷出版（恩格斯整理）。", "source": "S5e", "confidence": "medium", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1886, "events": [
        {"text": "8 月 18 日恩格斯致倍倍尔信，正面采用并论证「马克思主义」概念。",
         "source": "S5e", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1887, "events": [
        {"text": "恩格斯出席斯温西工会代表大会，声明大陆社会主义已不再可怕（《宣言》1890 年序言追溯）。",
         "source": "S2c", "confidence": "low", "license": "TRANSLATION-CPC-PENDING"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1888, "events": [
        {"text": "赛米尔·穆尔翻译、作者认可的《宣言》英译本在伦敦出版，恩格斯校订加注并撰序。",
         "source": "S2c", "confidence": "low", "license": "TRANSLATION-CPC-PENDING"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1890, "events": [
        {"text": "5 月 1 日恩格斯于伦敦撰写《宣言》德文版序言。", "source": "S2c", "confidence": "low", "license": "TRANSLATION-CPC-PENDING"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1891, "events": [
        {"text": "5 月 12 日恩格斯于伦敦撰写德文第四版序言。", "source": "S2c", "confidence": "low", "license": "TRANSLATION-CPC-PENDING"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1892, "events": [
        {"text": "2 月 10 日恩格斯于伦敦撰写波兰文版序言。", "source": "S2c", "confidence": "low", "license": "TRANSLATION-CPC-PENDING"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1893, "events": [
        {"text": "2 月 1 日恩格斯于伦敦撰写意大利文版序言。", "source": "S2c", "confidence": "low", "license": "TRANSLATION-CPC-PENDING"},
    ], "works": [], "worldContext": []},
    {"person": "marx", "year": 1894, "events": [
        {"text": "11 月《资本论》第三卷出版（恩格斯整理）。", "source": "S5e", "confidence": "medium", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    # ── 恩格斯：早年与流亡时期 ──────────────────────────────────────────────
    {"person": "engels", "year": 1837, "events": [
        {"text": "中学辍学，遵父命学习经商。", "source": "S5e", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "engels", "year": 1838, "events": [
        {"text": "8 月赴不来梅一家批发商行学习商业与外贸外汇业务。", "source": "S5f", "confidence": "medium", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "engels", "year": 1841, "events": [
        {"text": "3 月底离开不来梅；9 月底赴柏林服一年兵役，军训之余旁听柏林大学课程。",
         "source": "S5f", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "engels", "year": 1842, "events": [
        {"text": "秋赴曼彻斯特欧门—恩格斯纺织厂任职。", "source": "S5e", "confidence": "medium", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "engels", "year": 1843, "events": [
        {"text": "年底到科隆《莱茵报》拜访马克思，两人第一次见面。", "source": "S5e", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "engels", "year": 1847, "events": [
        {"text": "6 月出席共产主义者同盟第一次代表大会，受委托起草《共产主义信条草案》。",
         "source": "S5b", "confidence": "medium", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "engels", "year": 1849, "events": [
        {"text": "受通缉流亡，先到巴黎，后步行 700 多公里赴瑞士伯尔尼。", "source": "S5f", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "engels", "year": 1850, "events": [
        {"text": "11 月再到曼彻斯特父亲与人合伙的纺织厂工作，以收入资助马克思。",
         "source": "S5f", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "engels", "year": 1860, "events": [
        {"text": "出任公司襄理，对马克思月资助增至 10 英镑（1851—1869 年共汇款 3121 英镑）。",
         "source": "S5e", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "engels", "year": 1869, "events": [
        {"text": "本年为 1851—1869 长期汇款资助阶段的末年；结束经商经过待核（见 unresolved）。",
         "source": "S5e", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "engels", "year": 1870, "events": [
        {"text": "9 月脱离曼彻斯特棉纺企业，迁居伦敦，与马克思长期团聚并参加国际总委员会。",
         "source": "S5f", "confidence": "medium", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
    {"person": "engels", "year": 1889, "events": [
        {"text": "巴黎工人代表大会再度宣布在法律上确立八小时正常工作日（《宣言》1890 年序言追溯）。",
         "source": "S2c", "confidence": "low", "license": "TRANSLATION-CPC-PENDING"},
    ], "works": [], "worldContext": []},
    {"person": "engels", "year": 1884, "events": [
        {"text": "3 月起着手整理马克思遗稿；10 月 15 日致贝克尔信自述甘当第二提琴手。",
         "source": "S5e", "confidence": "low", "license": "PUBLIC-WEB-FACT"},
    ], "works": [], "worldContext": []},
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
    {"kind": "event", "anchor": "1819—1829 马克思童年逐年", "reason": "S1 DBpedia 无童年字段；S2 选读件无此段；S5a/S5j 公开网页仅核到 1830 入学，逐年无可核条目", "source": "S1/S5a", "confidence": "low"},
    {"kind": "event", "anchor": "1839 柏林大学时期", "reason": "S1 无；S2 无；S5j 慕课章节仅覆盖 1837/1840 节点；该年无可达出处", "source": "S5j", "confidence": "low"},
    {"kind": "event", "anchor": "1853—1854 伦敦流亡/论坛报撰稿年表", "reason": "S5c/S5l 居所编年止于 1852/1855；S5e 仅记 1851 通讯员；逐年撰稿无出处", "source": "S5c/S5e", "confidence": "low"},
    {"kind": "event", "anchor": "1858 经济学手稿进度", "reason": "S2a 仅落 1857—1858 手稿整体；1858 单年活动无出处", "source": "S2a", "confidence": "low"},
    {"kind": "event", "anchor": "1869 恩格斯结束经商经过", "reason": "S5e 仅记汇款区间 1851—1869；结束经商的具体年份与经过未在可达页面核到；1869 条目按区间末年落，confidence low", "source": "S5e", "confidence": "low"},
    {"kind": "event", "anchor": "1872 海牙代表大会", "reason": "S1 无；S5 各页未载大会行踪与发言", "source": "S1", "confidence": "low"},
    {"kind": "event", "anchor": "1882 马克思疗养旅行行程", "reason": "S2c 仅落俄译序言；具体疗养路线无出处", "source": "S2c", "confidence": "low"},
    {"kind": "event", "anchor": "恩格斯 1821—1836 童年/求学", "reason": "S1 无；S5e/S5f 早年从 1837 辍学习商起述，此前逐年无出处", "source": "S5e/S5f", "confidence": "low"},
    {"kind": "event", "anchor": "恩格斯 1846—1848 布鲁塞尔/革命期逐日", "reason": "S5b/S5f 仅落同盟大会与 1849 流亡节点，逐日行踪无出处", "source": "S5b/S5f", "confidence": "low"},
    {"kind": "event", "anchor": "1857—1863 报刊撰稿与手稿逐年", "reason": "除 1857/1859/1861/1862/1863 锚点外，逐年无出处", "source": "S2a/S5e", "confidence": "low"},
    {"kind": "event", "anchor": "1878—1882 马克思晚年疾病/疗养", "reason": "除 1880/1881/1882 锚点外无出处", "source": "S1", "confidence": "low"},
    {"kind": "world-context", "anchor": "1818—1895 逐年同期世界史", "reason": "世界史条目无可达公版/CC0 源；worldContext 数组本轮留空，待公版编年史接入后补", "source": "—", "confidence": "low"},
    {"kind": "concept-excerpt", "anchor": "全部概念的原著德/英公版原文摘录", "reason": "MIA/Wikisource/PG/Archive 均不可达，未取到公版原文；当前摘录为中文选读件译文，已标译本", "source": "S2a/S2b/S2c", "confidence": "low"},
    {"kind": "route-coord", "anchor": "波恩（马克思）", "reason": "DBpedia 实体无坐标谓词；仓内地名表未收录；坐标留 null，渲染侧跳过不画断线", "source": "S1", "confidence": "low"},
    {"kind": "route-year", "anchor": "科隆/卡尔斯巴德/巴黎(恩格斯)/布鲁塞尔(恩格斯) 起止年份", "reason": "不来梅 1838、曼彻斯特 1842/1850、伦敦 1849/1883 已补；其余居留起止年仍无出处，fromYear/toYear 留 null", "source": "S1/S4", "confidence": "low"},
    {"kind": "translation-license", "anchor": "编译局/人民出版社通行译本版权状态", "reason": "译本版权归属与授权范围待法务复核；本轮以 TRANSLATION-CPC-PENDING 标注，开源包禁入", "source": "—", "confidence": "low"},
    {"kind": "work", "anchor": "政治经济学批判大纲（1844，署名存疑）", "reason": "仓内选读件署名为马克思，通行考订为恩格斯 1844 年著作；署名歧义未核清前不入库", "source": "S2a", "confidence": "low"},
    {"kind": "work", "anchor": "《英国工人阶级状况》出版年 1844/1845 分歧", "reason": "DBpedia 链接标 1844，仓内选读件标 1845；年份分歧未核清前按选读件 1845 落，分歧记入待核", "source": "S1/S2a", "confidence": "low"},
    {"kind": "conflict", "anchor": "1864 第一国际成立日期", "reason": "S2c 序言追溯作 9 月 28 日成立大会；S5d 记 10 月 11 日正式成立；两套日期并存待核", "source": "S2c/S5d", "confidence": "low"},
    {"kind": "conflict", "anchor": "大英博物馆阅览证年份", "reason": "S5c 作 1850 年 6 月；中国网视频页作 1852 年 6 月；本轮按 S5c 落 1850，分歧待核", "source": "S5c", "confidence": "low"},
    {"kind": "conflict", "anchor": "第一国际解散年份", "reason": "S2c 序言追溯作 1874 年解散；S5d 记 1876 年正式宣布解散；两条目并存，分歧待核", "source": "S2c/S5d", "confidence": "low"},
    {"kind": "conflict", "anchor": "马恩科隆首晤年份", "reason": "S5e 作 1843 年底科隆拜访；另有公开页面作 1842 年 11 月；本轮按 S5e 落 1843 年底，分歧待核", "source": "S5e", "confidence": "low"},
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


def _norm_text(text) -> str:
    """事件文本归一化（去空白），供 year+text 去重。"""
    return re.sub(r"\s+", "", str(text))


def merge_timeline_rows(*row_lists):
    """按 (person, year) 归并多组时间轴种子；事件按文本、著作按标题+年份去重。"""
    by, order = {}, []
    for rows in row_lists:
        for row in rows:
            key = (row["person"], row["year"])
            if key not in by:
                by[key] = {"person": row["person"], "year": row["year"],
                           "events": [], "works": [], "worldContext": []}
                order.append(key)
            entry = by[key]
            for ev in row.get("events", []):
                if not any(_norm_text(x["text"]) == _norm_text(ev["text"]) for x in entry["events"]):
                    entry["events"].append(ev)
            for w in row.get("works", []):
                if not any((x["title"], x["year"]) == (w["title"], w["year"]) for x in entry["works"]):
                    entry["works"].append(w)
            for wc in row.get("worldContext", []):
                if wc not in entry["worldContext"]:
                    entry["worldContext"].append(wc)
    return [by[k] for k in order]


def build_timeline():
    """组装时间轴；age 由脚本计算。"""
    entries = []
    for row in merge_timeline_rows(TIMELINE_SEED, TIMELINE_R2_SEED):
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


def mine_local() -> int:
    """--mine-local：逐行扫描选读件快照，抽 18xx 年份候选写 mined_local.json（审计留痕）。

    原始候选不直接并入产品；入产品的条目已逐条人工核定落 TIMELINE_R2_SEED。
    每条候选记 source=<源码>:<文件名>:L<行号>、license=TRANSLATION-CPC-PENDING。

    读取侧 glob 最新 marx-* 输入快照；写出侧落 CACHE_DIR（main 按单点日期回填）。
    """
    if not CACHE_DIR:
        print("MARX-DATA: FAIL 输出目录未解析（main 未回填派生日期）", file=sys.stderr)
        sys.exit(2)
    read_dir = _latest_snapshot(MARX_PREFIX)
    os.makedirs(CACHE_DIR, exist_ok=True)
    candidates = []
    for fn, sid in LOCAL_SOURCE_FILES.items():
        path = read_dir / fn
        if not path.exists():
            continue
        lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
        for i, line in enumerate(lines, 1):
            years = sorted(set(re.findall(r"18\d{2}", line)))
            if not years:
                continue
            candidates.append({
                "file": fn, "line": i, "years": years,
                "kind": "header" if line.strip().startswith("#") else "body",
                "text": line.strip()[:200],
                "source": f"{sid}:{fn}:L{i}",
                "license": "TRANSLATION-CPC-PENDING",
                "confidence": "low",
            })
    payload = {
        "generated": date.today().isoformat(),
        "sourceDir": os.path.relpath(CACHE_DIR, REPO_ROOT),
        "note": "R2 --mine-local 原始候选；入产品条目已逐条核定并落 TIMELINE_R2_SEED，原始候选仅作审计留痕。",
        "candidates": candidates,
    }
    out = os.path.join(CACHE_DIR, "mined_local.json")
    with open(out, "w", encoding="utf-8") as f:
        json.dump(payload, f, ensure_ascii=False, indent=1)
        f.write("\n")
    return len(candidates)


def build_sources_md(unresolved_count: int) -> str:
    snap_rel = f"data_scripts/_cache/{_latest_snapshot(MARX_PREFIX).name}"
    lines = [
        "# 马克思（D18）条目数据 · 来源与许可说明",
        "",
        "> 合规口径（备案 :955-961 逐字）：「Marx/Engels 著作公版 + 中文译本（中央编译局）+ Marxists Internet Archive + Wikidata（CC0）+ Wikipedia（CC BY-SA 标注）」；",
        "> 「只用公开出版物 + 公版信息 + 标注出处，不用内部/涉密数据」。",
        f"> 取用日期：2026-12-02。取源快照：`{snap_rel}/`。",
        "",
        "## 一、登记来源（每条 data 的 source 字段均可回此表）",
        "",
    ]
    for sid, s in SOURCES.items():
        lic = LICENSES[s["license"]]
        url = s["url"].replace("@SNAP@", snap_rel)
        lines += [
            f"### 源 {sid}：{s['name']}",
            f"- 许可：`{s['license']}` —— {lic['full']}",
            f"- 开源包收录：{'允许' if lic['openPackage'] else '禁入（译本 / BY-SA / 网页事实层 / 规格锚点 / 坐标表均不进 luowen-data）'}",
            f"- 取用日期：{s['retrieved']}",
            f"- 出处/URL：{url}",
            f"- 取用范围：{s['scope']}",
        ]
        if s.get("cache"):
            lines.append(f"- 仓内快照：{s['cache'].replace('@SNAP@', snap_rel)}")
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
    parser.add_argument("--mine-local", action="store_true",
                        help="扫描选读件快照抽取年份候选，写 mined_local.json（审计留痕，不并入产品）")
    parser.add_argument("--merge", action="store_true",
                        help="把 R2 新锚点按 year+text 去重合入 timeline.json，重写产物与清单")
    parser.add_argument("--date", help="快照目录日期 YYYYMMDD（默认今天；环境变量 LEGADO_DATA_DATE 亦可注入）")
    args = parser.parse_args()

    global CACHE_DIR
    stamp = _resolve_data_date(args.date)
    CACHE_DIR = os.path.join(CACHE_ROOT, f"{MARX_PREFIX}-{stamp}")

    if args.mine_local:
        n = mine_local()
        out_rel = os.path.relpath(os.path.join(CACHE_DIR, "mined_local.json"), REPO_ROOT)
        print(f"MARX-MINE: 候选 {n} 条 -> {out_rel}")
        return 0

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
