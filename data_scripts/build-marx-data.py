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
     解耦口径：种子只重建条目骨架；人工按出处订正的年份/详情须同步进种子，人工标记位
     （manual / manualSource）按条目 id 从既有产物合并保留，重跑不剥回。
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

末行固定: `MARX-DATA: OK（年份 N / 事件 E / 著作 W / 概念 C / 行迹 R / 未解 U / 许可 已落|待法务）`；未过则 `MARX-DATA: FAIL(...)`。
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

# DBpedia(BY-SA) 许可原文存档名；落库前必须存在，缺存档即门禁 FAIL（不许只写许可短码）。
LICENSE_ARCHIVE_NAME = "LICENSE-dbpedia.txt"

# ── 覆盖下限（任务书硬要求；未达标在 --check 中如实报赤字，不补造条目） ──
MIN_TIMELINE = 260          # R4 扩容：时间轴扁平记录 ≥260 条（生平事件 + 著作 + 世界史锚点）
MIN_CONCEPTS = 60           # R4 扩容：概念节点 ≥60
MIN_ROUTES = 22             # R4 扩容：城市行迹段 ≥22
MIN_MARX_ROUTES = 8
MIN_ENGELS_ROUTES = 5
YEAR_LO, YEAR_HI = 1818, 1895  # 时间轴大区间：马克思 1818—1883，恩格斯 1820—1895
KEY_YEARS = [1818, 1835, 1841, 1844, 1848, 1864, 1867, 1871, 1883]

BIRTH_YEAR = {"marx": 1818, "engels": 1820}
ALLOWED_KIND = {"著作", "论文", "书信", "手稿", "章节"}
ALLOWED_CONFIDENCE = {"high", "medium", "low"}
ALLOWED_ROUTE_REASON = {"求学", "流亡", "疗养", "赴会", "任职", "经商", "兵役", "迁居"}
ALLOWED_QUOTE_LANG = {"de", "en", "zh", None}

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
    "GEONAMES-BYSA": {
        "full": "GeoNames 城市清单 cities15000 结构化坐标事实，CC BY 3.0；app 侧署名 © GeoNames",
        "openPackage": False,
    },
    "PG-PD-PENDING": {
        "full": "Project Gutenberg 公版原著文本（作者逝世逾 70 年，原著 PD）；早期英译个别件残留旧版权注记，入开源包前须法务复核；本轮仅登记源锚点与字节/摘要，未取摘录入包",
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
    "HISTORY-CANON": {
        "full": "教科书级世界史常识骨架（公共领域史实记忆；本轮未取到在线公版编年史页，confidence 一律 low，待公版年表接入后逐条复核）",
        "openPackage": False,
    },
}

# ── Project Gutenberg 公版原著锚点目录（S8） ────────────────────────────────
# 口径：仅登记源锚点（URL / 字节 / sha256 / 对应在册概念或著作），不取英文/德文摘录入包；
# 早期英译个别件残留旧版权注记，开源包收录前须法务复核（license=PG-PD-PENDING）。
# anchor 为在册概念 id 或著作名；concepts 摘录字段本轮保持原样，不填译文/外文句段。
PG_ANCHORS = [
    {"pgId": 61, "lang": "EN", "author": "Karl Marx",
     "title": "The Communist Manifesto", "bytes": 94315,
     "sha256": "ba4623f09e411351ad4f34488289c70eceda8fb9d7977c1db64f0f01ed80cb59",
     "url": "https://www.gutenberg.org/cache/epub/61/pg61.txt",
     "anchor": "共产党宣言；概念 class-conflict / proletariat / communism"},
    {"pgId": 31193, "lang": "EN", "author": "Karl Marx",
     "title": "Manifesto of the Communist Party", "bytes": 114428,
     "sha256": "a9be3e03680a549508184829491dd7c2f1f1e6734db02c23e08f75400d1df12c",
     "url": "https://www.gutenberg.org/cache/epub/31193/pg31193.txt",
     "anchor": "共产党宣言（另一英译本）"},
    {"pgId": 1346, "lang": "EN", "author": "Karl Marx",
     "title": "The Eighteenth Brumaire of Louis Bonaparte", "bytes": 276779,
     "sha256": "af5e849d9eb157bf437ca46808357492f837709af3a44a93cba8e64fed310f95",
     "url": "https://www.gutenberg.org/cache/epub/1346/pg1346.txt",
     "anchor": "著作《路易·波拿巴的雾月十八日》"},
    {"pgId": 27814, "lang": "EN", "author": "Friedrich Engels",
     "title": "Feuerbach: The Roots of the Socialist Philosophy", "bytes": 161938,
     "sha256": "15a0e5b89a2cbc56a51bdf17cc6b20ce87d3838c8dbc7bde3746139816e5c84d",
     "url": "https://www.gutenberg.org/cache/epub/27814/pg27814.txt",
     "anchor": "概念 practice / historical-materialism（费尔巴哈论）"},
    {"pgId": 32966, "lang": "EN", "author": "Friedrich Engels",
     "title": "Revolution and Counter-Revolution; Or, Germany in 1848", "bytes": 288361,
     "sha256": "be016be5c6e59a4f536c93d9444d869520776bf73e92095905cbdfa519a46eb1",
     "url": "https://www.gutenberg.org/cache/epub/32966/pg32966.txt",
     "anchor": "世界史锚点 1848 德国革命"},
    {"pgId": 17306, "lang": "EN", "author": "Friedrich Engels",
     "title": "The Condition of the Working-Class in England in 1844", "bytes": 736497,
     "sha256": "25ff9b6ba4bef75632145e785f86acfaeeb0b437fd7f8f5409bf103eed7ae93b",
     "url": "https://www.gutenberg.org/cache/epub/17306/pg17306.txt",
     "anchor": "著作《英国工人阶级状况》"},
    {"pgId": 31933, "lang": "EN", "author": "Friedrich Engels",
     "title": "Landmarks of Scientific Socialism: \"Anti-Duehring\"", "bytes": 487465,
     "sha256": "2b3967ff6448165537490cc14ed73d742dabcceec42fe09c31ea17347d91eca0",
     "url": "https://www.gutenberg.org/cache/epub/31933/pg31933.txt",
     "anchor": "概念 dialectical-materialism / realm-freedom（反杜林论）"},
    {"pgId": 33111, "lang": "EN", "author": "Friedrich Engels",
     "title": "The origin of the family, private property, and the state", "bytes": 416334,
     "sha256": "bfa2671c6a925b8332e07ac5105cc7f05edc18298ae96e113b400c32a60af225",
     "url": "https://www.gutenberg.org/cache/epub/33111/pg33111.txt",
     "anchor": "概念 primitive-community / origin-family-state（家庭、私有制和国家的起源）"},
    {"pgId": 39257, "lang": "EN", "author": "Friedrich Engels",
     "title": "Socialism, Utopian and Scientific", "bytes": 180149,
     "sha256": "b8a6d2c1820113230b6d02666373400e9a3ad01edbeeb101fa431acd20ad87a8",
     "url": "https://www.gutenberg.org/cache/epub/39257/pg39257.txt",
     "anchor": "概念 utopian-socialism / scientific-socialism（社会主义从空想到科学的发展）"},
    {"pgId": 32370, "lang": "EN", "author": "Karl Marx",
     "title": "Secret Diplomatic History of The Eighteenth Century", "bytes": 220103,
     "sha256": "082ed41a31f183ef148900721947a907a26b7ff95480080360d4edc3f4566fa1",
     "url": "https://www.gutenberg.org/cache/epub/32370/pg32370.txt",
     "anchor": "著作《十八世纪外交史内幕》"},
    {"pgId": 64327, "lang": "DE", "author": "Friedrich Engels",
     "title": "Der Briefwechsel zwischen Friedrich Engels und Karl Marx 1844 bis 1883, Erster Band",
     "bytes": 1224282,
     "sha256": "be9338c6093bc97a73e378fdb9d0aeca3711db5324337f73b0200f9708a30bfb",
     "url": "https://www.gutenberg.org/cache/epub/64327/pg64327.txt",
     "anchor": "马恩书信集锚点（第一卷，德文）"},
]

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
    # ── R4 世界史常识骨架：只落教科书级重大锚点；未取到在线公版编年史，confidence low ──
    "S6": {
        "name": "教科书级世界史常识骨架（1818—1895 重大史事锚点；未取到在线公版年表）",
        "license": "HISTORY-CANON",
        "retrieved": "2026-12-02",
        "url": "仓内常识骨架；待公版编年史（MIA/Wikisource/PG 可达后）逐条复核",
        "scope": "同期世界史锚点（革命、危机、公社、战争、工人运动）；年份为通行史学年表，城市坐标取 S1/S3 离线表；细节不展开、不引原文",
    },
    "S7": {
        "name": "GeoNames 城市清单 cities15000（离线快照，CC BY 3.0）",
        "license": "GEONAMES-BYSA",
        "retrieved": "2026-12-06",
        "url": "https://download.geonames.org/export/dump/cities15000.zip",
        "scope": "波恩/维也纳/布拉格/芝加哥等城市今址概位坐标；城市级精度，署名 © GeoNames",
    },
    "S8": {
        "name": "Project Gutenberg 公版原著文本目录（11 件离线快照）",
        "license": "PG-PD-PENDING",
        "retrieved": "2026-12-06",
        "url": "https://www.gutenberg.org/",
        "scope": "马克思/恩格斯原著英/德文公版锚点；仅登记 URL/字节/sha256 与在册概念·著作对应关系，不取摘录入包；英译旧版权注记待法务复核",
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

# 全球行迹段已迁移至 R4 层 NEW_ROUTE_SEGMENTS（见文件后部）；旧节点表废弃，不留兼容层。


# 未解清单：kind / anchor / reason / source / confidence
# kind: event / work / concept-excerpt / route-coord / route-year / world-context / translation-license
UNRESOLVED_SEED = [
    {"kind": "event", "anchor": "1819—1829 马克思童年逐年", "reason": "三锚：人名=马克思有；时间仅 1819—1829 区间、无逐年月日锚；地点源未载（特里尔为居所推定）。S1 DBpedia 无童年字段；S2 选读件无此段；S5a/S5j 公开网页仅核到 1830 入学。20261203 判定：维持未解，缺逐年时间锚与地点锚；待公版传记年表（书名·卷次·页）交叉，禁以现代译本年表仲裁", "source": "S1/S5a", "confidence": "low"},
    {"kind": "event", "anchor": "1839 柏林大学时期", "reason": "三锚：人名=马克思有；时间=1839 单年无月日；地点=柏林为居所推定、源未载。S1 无；S2 无；S5j 慕课章节仅覆盖 1837/1840 节点。20261203 判定：维持未解，缺该年事件与月日锚；待公版年表回源", "source": "S5j", "confidence": "low"},
    {"kind": "event", "anchor": "1853—1854 伦敦流亡/论坛报撰稿年表", "reason": "三锚：人名=马克思有；时间=1853/1854 区间无逐月；地点=伦敦为居所推定。S5c/S5l 居所编年止于 1852/1855；S5e 仅记 1851 通讯员。20261203 判定：维持未解，缺逐年撰稿篇目与月份锚；待公版书信/报刊编年（书名·卷次·页）", "source": "S5c/S5e", "confidence": "low"},
    {"kind": "event", "anchor": "1858 经济学手稿进度", "reason": "三锚：人名=马克思有；时间=1858 单年；地点=伦敦推定。S2a 仅落 1857—1858 手稿整体，1858 单年进度无出处。20261203 判定：维持未解，缺单年事件锚；待公版手稿编年交叉", "source": "S2a", "confidence": "low"},
    {"kind": "event", "anchor": "1869 恩格斯结束经商经过", "reason": "三锚：人名=恩格斯有；时间=1869（汇款区间末年推定，非确证）；地点=曼彻斯特推定。S5e 仅记汇款区间 1851—1869，结束经商的确切年月与经过未在可达页面核到，confidence low。20261203 判定：维持未解，缺结束经商的确切年月与经过锚；待公版年谱交叉", "source": "S5e", "confidence": "low"},
    {"kind": "event", "anchor": "1872 海牙代表大会", "reason": "三锚：人名=马克思（与会/发言未在源载）；时间=1872；地点=海牙。S1 无；S5 各页未载大会行踪与发言。20261203 判定：维持未解，缺人名与会锚与发言记录；待公版会议记录/编年史交叉", "source": "S1", "confidence": "low"},
    {"kind": "event", "anchor": "1882 马克思疗养旅行行程", "reason": "三锚：人名=马克思有；时间=1882；地点=疗养路线未载。S2c 仅落俄译序言。20261203 判定：维持未解，缺地点（路线）锚；待公版书信年谱交叉", "source": "S2c", "confidence": "low"},
    {"kind": "event", "anchor": "恩格斯 1821—1836 童年/求学", "reason": "三锚：人名=恩格斯有；时间=1821—1836 区间无逐年；地点=巴门推定。S1 无；S5e/S5f 早年从 1837 辍学习商起述，此前逐年无出处。20261203 判定：维持未解，缺逐年时间与地点锚；待公版年谱交叉", "source": "S5e/S5f", "confidence": "low"},
    {"kind": "event", "anchor": "恩格斯 1846—1848 布鲁塞尔/革命期逐日", "reason": "三锚：人名=恩格斯有；时间=1846—1848；地点=布鲁塞尔推定。S5b/S5f 仅落同盟大会与 1849 流亡节点，逐日行踪无出处。20261203 判定：维持未解，缺逐日行踪锚；待公版年谱交叉", "source": "S5b/S5f", "confidence": "low"},
    {"kind": "event", "anchor": "1857—1863 报刊撰稿与手稿逐年", "reason": "三锚：人名=马克思有；时间=区间，除 1857/1859/1861/1862/1863 锚点外逐年缺；地点=伦敦推定。20261203 判定：维持未解，缺逐年撰稿/手稿锚；待公版著作书信编年交叉", "source": "S2a/S5e", "confidence": "low"},
    {"kind": "event", "anchor": "1878—1882 马克思晚年疾病/疗养", "reason": "三锚：人名=马克思有；时间=区间，除 1880/1881/1882 锚点外缺；地点=伦敦/疗养地部分缺。S1 无。20261203 判定：维持未解，缺逐年疾病疗养锚；待公版年谱交叉", "source": "S1", "confidence": "low"},
    {"kind": "world-context", "anchor": "1818—1895 逐年同期世界史", "reason": "非个人事件；R4 已落教科书级重大锚点（S6）；逐年世界史仍无可达公版编年史，未逐年铺开。20261203 判定：维持未解，缺公版编年史页（书名·卷次·页）；confidence 一律 low，待公版年表接入后补", "source": "S6", "confidence": "low"},
    {"kind": "concept-excerpt", "anchor": "全部概念的原著德/英公版原文摘录", "reason": "PG 已可达并登记 11 件公版原著锚点（S8，仅源目录未取摘录）；MIA/Wikisource/Archive 仍 000 不可达。当前摘录为中文选读件译文，已标译本。20261207 判定：维持未解，缺德/英公版原文附中译；法务复核放行后逐条从 S8 取摘录", "source": "S2a/S2b/S2c/S8", "confidence": "low"},
    {"kind": "route-year", "anchor": "科隆/卡尔斯巴德/巴黎(恩格斯)/布鲁塞尔(恩格斯) 起止年月", "reason": "不来梅 1838、曼彻斯特 1842/1850、伦敦 1849/1883 已补；其余居留起止年月仍无出处，year/month 留 null。20261203 判定：维持未解，缺年月锚；待公版年谱交叉", "source": "S1/S4", "confidence": "low"},
    {"kind": "translation-license", "anchor": "编译局/人民出版社通行译本版权状态", "reason": "译本版权归属与授权范围待法务复核；本轮以 TRANSLATION-CPC-PENDING 标注，开源包禁入。20261203 判定：维持未解·待法务；非回源可销账项", "source": "—", "confidence": "low"},
    {"kind": "work", "anchor": "政治经济学批判大纲（1844，署名存疑）", "reason": "仓内选读件署名为马克思，通行考订为恩格斯 1844 年著作；署名歧义未核清前不入库。20261203 判定：维持未解，缺公版原刊/目录署名交叉（书名·版次·页）；禁以现代译本篇名仲裁", "source": "S2a", "confidence": "low"},
    {"kind": "work", "anchor": "《英国工人阶级状况》出版年 1844/1845 分歧", "reason": "DBpedia 链接标 1844，仓内选读件标 1845；年份分歧未核清前按选读件 1845 落。20261203 判定：维持未解，缺公版首版书目交叉（原版书名·出版地·版次·年）；待 PD 目录可达后仲裁", "source": "S1/S2a", "confidence": "low"},
    {"kind": "conflict", "anchor": "1864 第一国际成立日期", "reason": "三锚：人名=马克思/国际工人协会；地点=伦敦；时间两套——S2c 序言追溯 9 月 28 日成立大会，S5d 记 10 月 11 日正式成立。20261203 判定：维持未解，时间锚冲突待公版会议记录/编年史交叉", "source": "S2c/S5d", "confidence": "low"},
    {"kind": "conflict", "anchor": "大英博物馆阅览证年份", "reason": "三锚：人名=马克思；地点=伦敦；时间两套——S5c 作 1850 年 6 月，中国网视频页作 1852 年 6 月；本轮按 S5c 落 1850。20261203 判定：维持未解，时间锚冲突待公版书信年谱交叉", "source": "S5c", "confidence": "low"},
    {"kind": "conflict", "anchor": "第一国际解散年份", "reason": "三锚：地点=费城（1876 大会）；时间两套——S2c 序言追溯 1874 年解散，S5d 记 1876 年正式宣布解散。20261203 判定：维持未解，时间锚冲突待公版编年史交叉", "source": "S2c/S5d", "confidence": "low"},
    {"kind": "conflict", "anchor": "马恩科隆首晤年份", "reason": "三锚：人名=马克思/恩格斯；地点=科隆；时间两套——S5e 作 1843 年底科隆拜访，另有公开页面作 1842 年 11 月；本轮按 S5e 落 1843 年底。20261203 判定：维持未解，时间锚冲突待公版年谱交叉", "source": "S5e", "confidence": "low"},
]


# =========================================================================== #
# R4 扩容层（2026-12-02）：扁平时间轴记录 / 概念增补 / 城市行迹段 / 未解追加
# 口径：取不到的字段置 null 并进 NEW_UNRESOLVED；不凭记忆编年份与坐标。
# =========================================================================== #

# 城市坐标表（lon, lat, source）；null 表示离线快照与仓内地名表均未收录，渲染跳过。
CITY_COORDS = {
    "特里尔": (6.6414, 49.7567, "S1"),
    "波恩": (7.09549, 50.73438, "S7"),
    "柏林": (13.4050, 52.5200, "S1"),
    "耶拿": (11.5861, 50.9272, "S1"),
    "巴黎": (2.35, 48.86, "S3"),
    "布鲁塞尔": (4.3525, 50.8467, "S1"),
    "科隆": (6.9528, 50.9364, "S1"),
    "伦敦": (-0.1275, 51.5072, "S1"),
    "曼彻斯特": (-2.2452, 53.4790, "S1"),
    "巴门（今伍珀塔尔）": (7.1833, 51.2667, "S1"),
    "不来梅": (8.8072, 53.0758, "S1"),
    "卡尔斯巴德": (12.8725, 50.2306, "S1"),
    "维也纳": (16.37208, 48.20849, "S7"),
    "布拉格": (14.42076, 50.08804, "S7"),
    "汉堡": (9.99, 53.55, "S3"),
    "日内瓦": (6.14, 46.20, "S3"),
    "伯尔尼": (7.45, 46.94, "S3"),
    "里昂": (4.84, 45.76, "S3"),
    "费城": (-75.17, 39.95, "S3"),
    "芝加哥": (-87.65005, 41.85003, "S7"),
}

# 居留区间（起年, 止年, 城市）；用于给旧种子事件补城市与坐标。
RESIDENCE = {
    "marx": [
        (1818, 1835, "特里尔"), (1835, 1836, "波恩"), (1836, 1841, "柏林"),
        (1841, 1841, "耶拿"), (1841, 1842, "波恩"), (1842, 1843, "科隆"),
        (1843, 1845, "巴黎"), (1845, 1848, "布鲁塞尔"), (1848, 1849, "科隆"),
        (1849, 1849, "巴黎"), (1849, 1883, "伦敦"),
    ],
    "engels": [
        (1820, 1838, "巴门（今伍珀塔尔）"), (1838, 1841, "不来梅"),
        (1841, 1842, "柏林"), (1842, 1844, "曼彻斯特"), (1844, 1845, "巴黎"),
        (1845, 1849, "布鲁塞尔"), (1849, 1850, "伯尔尼"),
        (1850, 1870, "曼彻斯特"), (1870, 1895, "伦敦"),
    ],
}


def _residence_city(person: str, year: int | None) -> str | None:
    if year is None or person not in RESIDENCE:
        return None
    for lo, hi, city in RESIDENCE[person]:
        if lo <= year <= hi:
            return city
    return None


# 同期世界史锚点（kind=world）；城市坐标取离线表，城市未收录则坐标 null 入 unresolved。
# 字段：year, date, city, title, detail, source, confidence
NEW_WORLD = [
    (1825, None, "伦敦", "英国第一次普遍性生产过剩危机", "1825 年英国爆发第一次普遍性的生产过剩经济危机，波及主要工商业部门。", "S6", "low"),
    (1830, None, "巴黎", "法国七月革命", "巴黎人民起义推翻波旁复辟王朝，七月王朝建立，君主立宪派执政。", "S6", "low"),
    (1831, None, None, "里昂工人第一次起义", "法国里昂丝织工人为提高工资举行起义，是早期工人运动的重要事件。", "S6", "low"),
    (1832, None, "伦敦", "英国议会改革法案通过", "英国议会通过第一次改革法案，调整选区与选民资格，工业资产阶级进入议会。", "S6", "low"),
    (1834, None, None, "里昂工人第二次起义", "里昂工人再次起义，提出建立共和国的主张，被政府军镇压。", "S6", "low"),
    (1836, None, "伦敦", "英国宪章运动兴起", "伦敦工人协会成立，工人阶级争取普选权的宪章运动逐步展开。", "S6", "low"),
    (1838, None, "伦敦", "宪章派公布《人民宪章》", "宪章派公布争取普选权的六点主张，宪章运动形成全国性工人运动。", "S6", "low"),
    (1840, None, None, "鸦片战争爆发", "英国发动侵华战争，中国开始沦为半殖民地半封建社会。", "S6", "low"),
    (1844, None, None, "西里西亚纺织工人起义", "普鲁士西里西亚纺织工人起义，矛头指向资本剥削与工厂制度。", "S6", "low"),
    (1846, None, "伦敦", "英国废除谷物法", "英国议会废除谷物法，自由贸易政策确立，工业资本取得优势。", "S6", "low"),
    (1847, None, None, "欧洲经济危机", "1847 年欧洲爆发经济危机，加剧各国社会矛盾，为次年革命酝酿条件。", "S6", "low"),
    (1848, "1848-02", "巴黎", "法国二月革命", "巴黎人民起义推翻七月王朝，法兰西第二共和国成立。", "S6", "low"),
    (1848, "1848-03", "柏林", "柏林三月革命", "柏林工人与市民起义，迫使普鲁士国王改组政府、颁布宪法。", "S6", "low"),
    (1848, "1848-03", "维也纳", "维也纳三月革命", "维也纳人民起义推翻梅特涅政府，奥地利帝国境内民族运动高涨。", "S6", "low"),
    (1848, "1848-06", "巴黎", "巴黎六月起义", "巴黎工人六月起义，是无产阶级与资产阶级的第一次正面搏斗。", "S6", "low"),
    (1851, None, "伦敦", "伦敦万国工业博览会", "第一届世界博览会在伦敦水晶宫举行，展示工业革命成果。", "S6", "low"),
    (1853, None, None, "克里米亚战争爆发", "俄土战争演变为克里米亚战争，英法对俄开战。", "S6", "low"),
    (1857, None, None, "第一次世界性资本主义经济危机", "1857 年危机从美国爆发并席卷欧洲，是第一次世界性的生产过剩危机。", "S6", "low"),
    (1859, None, None, "印度民族大起义", "印度爆发反英民族大起义，反抗英国殖民统治。", "S6", "low"),
    (1859, None, "伦敦", "达尔文《物种起源》出版", "达尔文《物种起源》出版，提出生物进化论。", "S6", "low"),
    (1861, None, None, "俄国废除农奴制", "俄国颁布法令废除农奴制，走上资本主义发展道路。", "S6", "low"),
    (1861, None, None, "美国内战爆发", "美国南北战争爆发，为废除奴隶制而战。", "S6", "low"),
    (1863, None, None, "林肯颁布《解放黑人奴隶宣言》", "林肯颁布宣言，宣布叛乱各州奴隶获得自由。", "S6", "low"),
    (1865, None, None, "美国内战结束", "南方投降，美国内战结束，奴隶制被废除。", "S6", "low"),
    (1867, None, "伦敦", "英国第二次议会改革", "英国议会通过第二次改革法案，扩大选民范围。", "S6", "low"),
    (1868, None, None, "日本明治维新开始", "日本明治政府推行维新改革，走上近代化道路。", "S6", "low"),
    (1870, None, None, "普法战争爆发", "普鲁士与法国开战，法兰西第二帝国战败倾覆。", "S6", "low"),
    (1871, "1871-03", "巴黎", "巴黎公社成立", "巴黎工人建立公社，是无产阶级夺取政权的第一次尝试。", "S6", "low"),
    (1871, None, "柏林", "德意志帝国统一", "德意志各邦统一为德意志帝国，俾斯麦任首相。", "S6", "low"),
    (1873, None, None, "1873 年世界性经济危机", "1873 年爆发世界性经济危机，长期萧条席卷欧美。", "S6", "low"),
    (1876, None, None, "第一国际费城代表大会", "第一国际在费城代表大会上宣布解散，各国工人政党独立发展。", "S6", "low"),
    (1882, None, None, "德奥同盟缔结", "德国与奥匈帝国缔结军事同盟，欧洲列强分化为两大军事集团。", "S6", "low"),
    (1886, None, "芝加哥", "芝加哥工人五一大罢工", "芝加哥工人为争取八小时工作日举行罢工，成为五一国际劳动节的起源。", "S6", "low"),
    (1889, None, "巴黎", "第二国际成立大会", "各国社会主义政党代表在巴黎召开大会，第二国际成立。", "S6", "low"),
    (1818, None, "伦敦", "《弗兰肯斯坦》出版", "玛丽·雪莱《弗兰肯斯坦》出版，科幻文学早期代表作。", "S6", "low"),
    (1821, None, None, "拿破仑·波拿巴去世", "拿破仑病逝于圣赫勒拿岛，欧洲复辟格局延续。", "S6", "low"),
    (1825, None, None, "俄国十二月党人起义", "俄国贵族军官在圣彼得堡发动起义，要求立宪，被镇压。", "S6", "low"),
    (1830, None, "曼彻斯特", "利物浦—曼彻斯特铁路通车", "世界上第一条城际客运铁路通车，铁路时代开启。", "S6", "low"),
    (1833, None, "伦敦", "英国废除殖民地奴隶制", "英国议会通过法案废除殖民地奴隶制。", "S6", "low"),
    (1837, None, "伦敦", "维多利亚女王即位", "维多利亚女王即位，英国进入工业繁荣与殖民扩张时期。", "S6", "low"),
    (1839, None, "伦敦", "宪章派第二次请愿", "宪章派向议会递交第二次请愿书，签名者众。", "S6", "low"),
    (1842, None, "伦敦", "宪章派第三次请愿", "宪章派第三次请愿被镇压，工人运动转入低潮。", "S6", "low"),
    (1849, None, None, "法兰克福国民议会", "德意志各邦资产阶级自由派在法兰克福召开国民议会，谋求统一。", "S6", "low"),
    (1850, None, None, "加利福尼亚淘金热兴起", "美国加利福尼亚发现金矿，淘金热兴起。", "S6", "low"),
    (1851, None, None, "太平天国起义", "1851 年 1 月金田起义，建号太平天国；1853 年攻克南京、定都天京。", "S6", "low"),
    (1856, None, "巴黎", "克里米亚战争结束", "交战各方签订巴黎和约，克里米亚战争结束。", "S6", "low"),
    (1856, None, None, "第二次鸦片战争爆发", "英法联合发动侵华战争，中国半殖民地化加深。", "S6", "low"),
    (1860, None, None, "林肯当选美国总统", "林肯当选美国总统，南北矛盾激化。", "S6", "low"),
    (1862, None, None, "林肯颁布《宅地法》", "林肯颁布宅地法，鼓励西部垦殖。", "S6", "low"),
    (1863, None, None, "波兰民族起义", "波兰爆发反俄民族起义，遭俄国镇压。", "S6", "low"),
    (1864, None, "日内瓦", "红十字会成立", "日内瓦公约签署，国际红十字会成立。", "S6", "low"),
    (1866, None, "日内瓦", "第一国际日内瓦代表大会", "第一国际在日内瓦召开代表大会，通过八小时工作日等决议。", "S6", "low"),
    (1868, None, "布鲁塞尔", "第一国际布鲁塞尔代表大会", "第一国际在布鲁塞尔召开代表大会，讨论所有制问题。", "S6", "low"),
    (1869, None, None, "苏伊士运河通航", "苏伊士运河竣工通航，缩短欧亚航路。", "S6", "low"),
    (1872, None, None, "第一国际海牙代表大会", "第一国际在海牙召开代表大会，总委员会迁往纽约。", "S6", "low"),
    (1878, None, None, "柏林会议", "欧洲列强在柏林召开会议，调整巴尔干势力划分。", "S6", "low"),
    (1885, None, None, "印度国民大会党成立", "印度国民大会党成立，印度民族运动形成全国性组织。", "S6", "low"),
    (1890, None, "伦敦", "五一节首次大规模示威", "恩格斯参与组织伦敦五一工人示威，五一国际劳动节形成传统。", "S6", "low"),
    (1830, None, None, "波兰十一月起义", "波兰爆发反俄十一月起义，次年被镇压。", "S6", "low"),
    (1844, None, None, "西里西亚织工起义", "德国西里西亚纺织工人起义，早期工人运动事件。", "S6", "low"),
    (1861, None, None, "美国内战爆发", "美国南北战争爆发，奴隶制存废与联邦统一成为焦点。", "S6", "low"),
    (1865, None, None, "美国内战结束", "南北战争结束，林肯遇刺，奴隶制废除。", "S6", "low"),
    (1870, None, None, "普法战争爆发", "普鲁士与法国开战，次年法国战败，德意志统一加速。", "S6", "low"),
    (1873, None, None, "1873 年世界经济危机", "欧美爆发周期性经济危机，长期萧条开始。", "S6", "low"),
    (1882, None, None, "德奥同盟形成", "德国与奥匈帝国缔结同盟，欧洲两大军事集团雏形出现。", "S6", "low"),
    (1831, None, "里昂", "里昂工人起义", "法国里昂纺织工人起义，早期工人阶级独立斗争。", "S6", "low"),
    (1847, None, None, "1847 年欧洲经济危机", "欧洲爆发经济危机与农业歉收，社会矛盾激化，临近革命。", "S6", "low"),
    (1851, None, "伦敦", "伦敦万国博览会", "首届世界博览会在伦敦水晶宫举办，展示工业革命成果。", "S6", "low"),
]

# 著作章节级记录（kind=章节）；逐条对应选读件快照标题行，source 锚定 S2a/S2b/S2c。
# 字段：person, year, title, work, source, license
NEW_SECTION_WORKS = [
    # S2a src_makesi.txt
    ("marx", 1848, "《共产党宣言》· 引言", "共产党宣言", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1848, "《共产党宣言》· 第一章 资产者和无产者", "共产党宣言", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1848, "《共产党宣言》· 第二章 无产者和共产党人", "共产党宣言", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1848, "《共产党宣言》· 结尾", "共产党宣言", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1848, "《共产党宣言》· 第三章 社会主义的和共产主义的文献", "共产党宣言", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1848, "《共产党宣言》· 第四章 共产党人对各种反对党派的态度", "共产党宣言", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1845, "《关于费尔巴哈的提纲》", "关于费尔巴哈的提纲", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1859, "《政治经济学批判》序言 · 唯物史观的经典表述", "政治经济学批判·序言", "S2a", "TRANSLATION-CPC-PENDING"),
    ("engels", 1883, "《在马克思墓前的讲话》", "在马克思墓前的讲话", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1844, "《1844 年经济学哲学手稿》· 异化劳动", "1844 年经济学哲学手稿", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1846, "《德意志意识形态》· 节选", "德意志意识形态", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1867, "《资本论》第一卷 · 商品与剩余价值", "资本论·第一卷", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1875, "《哥达纲领批判》· 过渡时期与两个阶段", "哥达纲领批判", "S2a", "TRANSLATION-CPC-PENDING"),
    ("engels", 1880, "《社会主义从空想到科学的发展》· 节选", "社会主义从空想到科学的发展", "S2a", "TRANSLATION-CPC-PENDING"),
    ("engels", 1884, "《家庭、私有制和国家的起源》· 节选", "家庭、私有制和国家的起源", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1852, "《路易·波拿巴的雾月十八日》· 节选", "路易·波拿巴的雾月十八日", "S2a", "TRANSLATION-CPC-PENDING"),
    ("engels", 1876, "《劳动在从猿到人转变过程中的作用》· 节选", "劳动在从猿到人转变过程中的作用", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1844, "《黑格尔法哲学批判》导言", "黑格尔法哲学批判·导言", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1844, "《论犹太人问题》", "论犹太人问题", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1847, "《哲学的贫困》", "哲学的贫困", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1845, "《神圣家族》", "神圣家族", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1847, "《雇佣劳动与资本》", "雇佣劳动与资本", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1865, "《工资、价格和利润》", "工资、价格和利润", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1871, "《法兰西内战》", "法兰西内战", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1852, "马克思致约·魏德迈（1852 年 3 月 5 日）", "致魏德迈书信", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1857, "《1857—1858 年经济学手稿》· 三大社会形态", "1857—1858 年经济学手稿", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1863, "《剩余价值理论》· 节选", "剩余价值理论", "S2a", "TRANSLATION-CPC-PENDING"),
    ("engels", 1878, "《反杜林论》· 节选", "反杜林论", "S2a", "TRANSLATION-CPC-PENDING"),
    ("engels", 1883, "《自然辩证法》· 节选", "自然辩证法", "S2a", "TRANSLATION-CPC-PENDING"),
    ("engels", 1845, "《英国工人阶级状况》· 节选", "英国工人阶级状况", "S2a", "TRANSLATION-CPC-PENDING"),
    ("engels", 1873, "《论权威》", "论权威", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1846, "《德意志意识形态》· 共产主义是现实的运动", "德意志意识形态", "S2a", "TRANSLATION-CPC-PENDING"),
    ("engels", 1867, "《卡尔·马克思〈资本论〉第一卷书评》", "资本论一卷书评", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1844, "《1844 年经济学哲学手稿》· 私有财产与共产主义", "1844 年经济学哲学手稿", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1844, "《1844 年经济学哲学手稿》· 货币", "1844 年经济学哲学手稿", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1867, "《资本论》第一卷 · 商品的二因素和劳动的二重性", "资本论·第一卷", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1867, "《资本论》第一卷 · 货币转化为资本", "资本论·第一卷", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1867, "《资本论》第一卷 · 绝对剩余价值和相对剩余价值", "资本论·第一卷", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1867, "《资本论》第一卷 · 资本积累的一般规律", "资本论·第一卷", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1867, "《资本论》第一卷 · 所谓原始积累", "资本论·第一卷", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1894, "《资本论》第三卷 · 利润率趋向下降的规律", "资本论·第三卷", "S2a", "TRANSLATION-CPC-PENDING"),
    ("engels", 1880, "《社会主义从空想到科学的发展》· 空想社会主义", "社会主义从空想到科学的发展", "S2a", "TRANSLATION-CPC-PENDING"),
    ("engels", 1880, "《社会主义从空想到科学的发展》· 辩证法与唯物史观", "社会主义从空想到科学的发展", "S2a", "TRANSLATION-CPC-PENDING"),
    ("engels", 1886, "《路德维希·费尔巴哈和德国古典哲学的终结》· 节选", "路德维希·费尔巴哈和德国古典哲学的终结", "S2a", "TRANSLATION-CPC-PENDING"),
    ("engels", 1884, "《家庭、私有制和国家的起源》· 氏族与国家", "家庭、私有制和国家的起源", "S2a", "TRANSLATION-CPC-PENDING"),
    ("engels", 1872, "《论住宅问题》· 节选", "论住宅问题", "S2a", "TRANSLATION-CPC-PENDING"),
    ("engels", 1878, "《反杜林论》· 自由与必然", "反杜林论", "S2a", "TRANSLATION-CPC-PENDING"),
    # S2b src_cn_makesi_x.txt
    ("marx", 1885, "《资本论》第二卷 · 第二十一章 积累和扩大再生产", "资本论·第二卷", "S2b", "TRANSLATION-CPC-PENDING"),
    ("marx", 1894, "《资本论》第三卷 · 第三十八章 级差地租：概论", "资本论·第三卷", "S2b", "TRANSLATION-CPC-PENDING"),
    ("marx", 1894, "《资本论》第三卷 · 第三十九章 级差地租的第一形式", "资本论·第三卷", "S2b", "TRANSLATION-CPC-PENDING"),
    ("marx", 1894, "《资本论》第三卷 · 第四十章 级差地租的第二形式", "资本论·第三卷", "S2b", "TRANSLATION-CPC-PENDING"),
    ("marx", 1894, "《资本论》第三卷 · 第四十五章 绝对地租", "资本论·第三卷", "S2b", "TRANSLATION-CPC-PENDING"),
    ("marx", 1894, "《资本论》第三卷 · 第四十八章 三位一体的公式", "资本论·第三卷", "S2b", "TRANSLATION-CPC-PENDING"),
    ("marx", 1894, "《资本论》第三卷 · 第五十一章 分配关系和生产关系", "资本论·第三卷", "S2b", "TRANSLATION-CPC-PENDING"),
    ("marx", 1894, "《资本论》第三卷 · 第五十二章 阶级", "资本论·第三卷", "S2b", "TRANSLATION-CPC-PENDING"),
    ("marx", 1894, "《资本论》第三卷 · 第十八章 商人资本", "资本论·第三卷", "S2b", "TRANSLATION-CPC-PENDING"),
    ("marx", 1894, "《资本论》第三卷 · 第十三章 利润率下降规律", "资本论·第三卷", "S2b", "TRANSLATION-CPC-PENDING"),
    ("marx", 1894, "《资本论》第三卷 · 第十四章 起反作用的原因", "资本论·第三卷", "S2b", "TRANSLATION-CPC-PENDING"),
    ("marx", 1894, "《资本论》第三卷 · 第十五章 规律的内部矛盾", "资本论·第三卷", "S2b", "TRANSLATION-CPC-PENDING"),
    ("marx", 1894, "《资本论》第三卷 · 第十六章 商品资本转化为货币资本", "资本论·第三卷", "S2b", "TRANSLATION-CPC-PENDING"),
    ("marx", 1894, "《资本论》第三卷 · 第十七章 商业利润", "资本论·第三卷", "S2b", "TRANSLATION-CPC-PENDING"),
    # S2c src_cn_makesi_zz.txt
    ("engels", 1880, "《社会主义从空想到科学的发展》· 马克思法文版前言", "社会主义从空想到科学的发展", "S2c", "TRANSLATION-CPC-PENDING"),
    ("engels", 1880, "《社会主义从空想到科学的发展》· 一", "社会主义从空想到科学的发展", "S2c", "TRANSLATION-CPC-PENDING"),
    ("engels", 1880, "《社会主义从空想到科学的发展》· 二", "社会主义从空想到科学的发展", "S2c", "TRANSLATION-CPC-PENDING"),
    ("engels", 1880, "《社会主义从空想到科学的发展》· 三", "社会主义从空想到科学的发展", "S2c", "TRANSLATION-CPC-PENDING"),
    ("marx", 1848, "《共产党宣言》· 前言（一）", "共产党宣言", "S2c", "TRANSLATION-CPC-PENDING"),
    ("marx", 1848, "《共产党宣言》· 前言（二）", "共产党宣言", "S2c", "TRANSLATION-CPC-PENDING"),
    ("marx", 1846, "《德意志意识形态·费尔巴哈》· [Ⅰ]", "德意志意识形态", "S2c", "TRANSLATION-CPC-PENDING"),
    ("marx", 1846, "《德意志意识形态·费尔巴哈》· [Ⅱ]", "德意志意识形态", "S2c", "TRANSLATION-CPC-PENDING"),
    ("marx", 1846, "《德意志意识形态·费尔巴哈》· [Ⅲ]", "德意志意识形态", "S2c", "TRANSLATION-CPC-PENDING"),
    ("marx", 1846, "《德意志意识形态·费尔巴哈》· [Ⅳ]", "德意志意识形态", "S2c", "TRANSLATION-CPC-PENDING"),
    ("marx", 1891, "《哥达纲领批判》· 恩格斯 1891 年版序言", "哥达纲领批判", "S2c", "TRANSLATION-CPC-PENDING"),
    ("marx", 1844, "《1844 年经济学哲学手稿》· 异化劳动和私有财产（上）", "1844 年经济学哲学手稿", "S2b", "TRANSLATION-CPC-PENDING"),
    ("marx", 1844, "《1844 年经济学哲学手稿》· 异化劳动和私有财产（下）", "1844 年经济学哲学手稿", "S2b", "TRANSLATION-CPC-PENDING"),
    ("marx", 1885, "《资本论》第二卷 · 第二十一章（下）", "资本论·第二卷", "S2b", "TRANSLATION-CPC-PENDING"),
    ("marx", 1894, "《资本论》第三卷 · 节选二（上）", "资本论·第三卷", "S2c", "TRANSLATION-CPC-PENDING"),
    ("marx", 1894, "《资本论》第三卷 · 节选二（下）", "资本论·第三卷", "S2c", "TRANSLATION-CPC-PENDING"),
    ("marx", 1894, "《资本论》第三卷 · 节选三 第十八章", "资本论·第三卷", "S2c", "TRANSLATION-CPC-PENDING"),
    ("marx", 1894, "《资本论》第三卷 · 节选三 第五篇", "资本论·第三卷", "S2c", "TRANSLATION-CPC-PENDING"),
    ("marx", 1894, "《资本论》第三卷 · 节选三 第二十一章", "资本论·第三卷", "S2c", "TRANSLATION-CPC-PENDING"),
    ("marx", 1894, "《资本论》第三卷 · 节选四 第三篇", "资本论·第三卷", "S2c", "TRANSLATION-CPC-PENDING"),
    ("engels", 1880, "《社会主义从空想到科学的发展》· 三（上）", "社会主义从空想到科学的发展", "S2a", "TRANSLATION-CPC-PENDING"),
    ("engels", 1880, "《社会主义从空想到科学的发展》· 三（下）", "社会主义从空想到科学的发展", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1846, "《德意志意识形态·费尔巴哈》· [Ⅱ]（上）", "德意志意识形态", "S2c", "TRANSLATION-CPC-PENDING"),
    ("marx", 1846, "《德意志意识形态·费尔巴哈》· [Ⅱ]（下）", "德意志意识形态", "S2c", "TRANSLATION-CPC-PENDING"),
    ("marx", 1846, "《德意志意识形态·费尔巴哈》· [Ⅳ]（上）", "德意志意识形态", "S2c", "TRANSLATION-CPC-PENDING"),
    ("marx", 1846, "《德意志意识形态·费尔巴哈》· [Ⅳ]（中）", "德意志意识形态", "S2c", "TRANSLATION-CPC-PENDING"),
    ("marx", 1846, "《德意志意识形态·费尔巴哈》· [Ⅳ]（下）", "德意志意识形态", "S2c", "TRANSLATION-CPC-PENDING"),
    ("marx", 1875, "《哥达纲领批判》· 第二部分（上）", "哥达纲领批判", "S2a", "TRANSLATION-CPC-PENDING"),
    ("marx", 1875, "《哥达纲领批判》· 第二部分（下）", "哥达纲领批判", "S2a", "TRANSLATION-CPC-PENDING"),
]

# 概念增补（R4）：prev/next 链在 build_concepts 中自动双向闭合；excerpt 为 null 入 unresolved。
# quote_lang：zh=中文选读件译文；de/en=公版原文（本轮不可达，未取到）；null=无摘录。
NEW_CONCEPTS = [
    {"id": "commodity-fetishism", "label": "商品拜物教", "firstYear": 1867, "work": "资本论·第一卷",
     "excerpt": "商品形式的奥秘不过在于：商品形式在人们面前把人们本身劳动的社会性质反映成劳动产品本身的物的性质。",
     "quote_lang": "zh", "prev": ["commodity"], "next": ["value-form"],
     "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "dictatorship-proletariat", "label": "无产阶级专政", "firstYear": 1875, "work": "哥达纲领批判",
     "excerpt": "这个时期的国家只能是无产阶级的革命专政。",
     "quote_lang": "zh", "prev": ["transition-period"], "next": ["lower-higher-stage"],
     "source": "S2c", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "capital-accumulation", "label": "资本积累", "firstYear": 1867, "work": "资本论·第一卷",
     "excerpt": "这就是资本主义积累的绝对的、一般的规律。",
     "quote_lang": "zh", "prev": ["surplus-value"], "next": ["reserve-army", "primitive-accumulation"],
     "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "reserve-army", "label": "产业后备军", "firstYear": 1867, "work": "资本论·第一卷",
     "excerpt": "产业后备军的相对量和财富的力量一同增长。",
     "quote_lang": "zh", "prev": ["capital-accumulation"], "next": ["exploitation"],
     "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "reproduction", "label": "再生产", "firstYear": 1885, "work": "资本论·第二卷",
     "excerpt": "在单个资本上发生的情况，也必然会在全年的总再生产上出现。",
     "quote_lang": "zh", "prev": ["surplus-value"], "next": ["simple-reproduction", "expanded-reproduction"],
     "source": "S2b", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "simple-reproduction", "label": "简单再生产", "firstYear": 1885, "work": "资本论·第二卷",
     "excerpt": None, "quote_lang": None, "prev": ["reproduction"], "next": ["expanded-reproduction"],
     "source": "S2b", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "expanded-reproduction", "label": "扩大再生产", "firstYear": 1885, "work": "资本论·第二卷",
     "excerpt": "扩大再生产的物质基础是在简单再生产内部生产出来的。",
     "quote_lang": "zh", "prev": ["reproduction", "simple-reproduction"], "next": [],
     "source": "S2b", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "ideology", "label": "意识形态", "firstYear": 1846, "work": "德意志意识形态",
     "excerpt": "意识在任何时候都只能是被意识到了的存在，而人们的存在就是他们的现实生活过程。",
     "quote_lang": "zh", "prev": ["false-consciousness"], "next": ["historical-materialism"],
     "source": "S2c", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "realm-freedom", "label": "自由王国", "firstYear": 1878, "work": "反杜林论",
     "excerpt": "自由不在于幻想中摆脱自然规律而独立，而在于认识这些规律，从而能够有计划地使自然规律为一定的目的服务。",
     "quote_lang": "zh", "prev": ["dialectical-materialism"], "next": [],
     "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "productive-forces", "label": "生产力", "firstYear": 1848, "work": "共产党宣言",
     "excerpt": "资产阶级在它的不到一百年的阶级统治中所创造的生产力，比过去一切世代创造的全部生产力还要多，还要大。",
     "quote_lang": "zh", "prev": ["practice"], "next": ["relations-production"],
     "source": "S2c", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "relations-production", "label": "生产关系", "firstYear": 1859, "work": "政治经济学批判·序言",
     "excerpt": "同他们的物质生产力的一定发展阶段相适合的生产关系。",
     "quote_lang": "zh", "prev": ["productive-forces"], "next": ["economic-base"],
     "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "economic-base", "label": "经济基础", "firstYear": 1859, "work": "政治经济学批判·序言",
     "excerpt": "这些生产关系的总和构成社会的经济结构。",
     "quote_lang": "zh", "prev": ["relations-production"], "next": ["superstructure"],
     "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "superstructure", "label": "上层建筑", "firstYear": 1859, "work": "政治经济学批判·序言",
     "excerpt": "有法律的和政治的上层建筑竖立其上并有一定的社会意识形式与之相适应。",
     "quote_lang": "zh", "prev": ["economic-base"], "next": ["historical-materialism"],
     "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "social-form", "label": "社会形态", "firstYear": 1859, "work": "政治经济学批判·序言",
     "excerpt": "无论哪一个社会形态，在它所能容纳的全部生产力发挥出来以前，是决不会灭亡的。",
     "quote_lang": "zh", "prev": ["social-formations"], "next": ["historical-materialism"],
     "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "division-labor", "label": "分工", "firstYear": 1875, "work": "哥达纲领批判",
     "excerpt": "在迫使个人奴隶般地服从分工的情形已经消失之后。",
     "quote_lang": "zh", "prev": ["lower-higher-stage"], "next": ["needs-principle"],
     "source": "S2c", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "needs-principle", "label": "按需分配", "firstYear": 1875, "work": "哥达纲领批判",
     "excerpt": "各尽所能，按需分配！",
     "quote_lang": "zh", "prev": ["division-labor"], "next": ["communism"],
     "source": "S2c", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "use-value", "label": "使用价值", "firstYear": 1867, "work": "资本论·第一卷",
     "excerpt": "物的有用性使物成为使用价值。",
     "quote_lang": "zh", "prev": ["commodity-duality"], "next": ["exchange-value"],
     "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "exchange-value", "label": "交换价值", "firstYear": 1867, "work": "资本论·第一卷",
     "excerpt": "交换价值首先表现为一种使用价值同另一种使用价值相交换的量的关系或比例。",
     "quote_lang": "zh", "prev": ["use-value"], "next": ["labor-duality"],
     "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "abstract-labor", "label": "抽象劳动", "firstYear": 1867, "work": "资本论·第一卷",
     "excerpt": "作为相同的或抽象的人类劳动，它形成商品价值。",
     "quote_lang": "zh", "prev": ["labor-duality"], "next": ["concrete-labor"],
     "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "concrete-labor", "label": "具体劳动", "firstYear": 1867, "work": "资本论·第一卷",
     "excerpt": "作为具体的有用劳动，它生产使用价值。",
     "quote_lang": "zh", "prev": ["abstract-labor"], "next": [],
     "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "organic-composition", "label": "资本有机构成", "firstYear": 1894, "work": "资本论·第三卷",
     "excerpt": "商品的生产价格和它的价值之比，是由生产它所用的资本的有机构成决定的。",
     "quote_lang": "zh", "prev": ["profit-rate-fall"], "next": ["ground-rent"],
     "source": "S2b", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "circulation", "label": "流通", "firstYear": 1885, "work": "资本论·第二卷",
     "excerpt": "商品资本转化为货币，代表剩余价值的剩余产品也转化为货币。",
     "quote_lang": "zh", "prev": ["money-capital"], "next": ["reproduction"],
     "source": "S2b", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "crisis", "label": "经济危机", "firstYear": 1885, "work": "资本论·第二卷",
     "excerpt": "这些条件转变为同样多的造成过程失常的条件，转变为同样多的危机的可能性。",
     "quote_lang": "zh", "prev": ["reproduction"], "next": ["profit-rate-fall"],
     "source": "S2b", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "nation", "label": "民族", "firstYear": 1848, "work": "共产党宣言",
     "excerpt": "各民族的精神产品成了公共的财产。",
     "quote_lang": "zh", "prev": ["proletariat"], "next": ["world-market"],
     "source": "S2c", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "world-market", "label": "世界市场", "firstYear": 1848, "work": "共产党宣言",
     "excerpt": "资产阶级，由于开拓了世界市场，使一切国家的生产和消费都成为世界性的了。",
     "quote_lang": "zh", "prev": ["nation"], "next": [],
     "source": "S2c", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "religion-critique", "label": "宗教批判", "firstYear": 1844, "work": "黑格尔法哲学批判·导言",
     "excerpt": "宗教是人民的鸦片。",
     "quote_lang": "zh", "prev": ["practice"], "next": ["civil-society", "political-emancipation"],
     "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "civil-society", "label": "市民社会", "firstYear": 1845, "work": "关于费尔巴哈的提纲",
     "excerpt": "直观的唯物主义，至多也只能做到对“市民社会”的单个人的直观。",
     "quote_lang": "zh", "prev": ["religion-critique"], "next": ["practice"],
     "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "human-essence", "label": "人的本质", "firstYear": 1845, "work": "关于费尔巴哈的提纲",
     "excerpt": "人的本质不是单个人所固有的抽象物，在其现实性上，它是一切社会关系的总和。",
     "quote_lang": "zh", "prev": ["practice"], "next": [],
     "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "species-being", "label": "类存在物", "firstYear": 1844, "work": "1844 年经济学哲学手稿",
     "excerpt": "人是类存在物，人把自身当作现有的、有生命的类来对待。",
     "quote_lang": "zh", "prev": ["alienation"], "next": ["private-property"],
     "source": "S2b", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "rent-differential", "label": "级差地租", "firstYear": 1894, "work": "资本论·第三卷",
     "excerpt": "级差地租是由于土地自然肥力的差别而产生的。",
     "quote_lang": "zh", "prev": ["ground-rent"], "next": ["rent-absolute"],
     "source": "S2b", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "rent-absolute", "label": "绝对地租", "firstYear": 1894, "work": "资本论·第三卷",
     "excerpt": "农产品的价值只有在这个前提下才能高于它们的生产价格。",
     "quote_lang": "zh", "prev": ["rent-differential"], "next": ["trinity-formula"],
     "source": "S2b", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "vulgar-economics", "label": "庸俗经济学", "firstYear": 1894, "work": "资本论·第三卷",
     "excerpt": "庸俗经济学无非是对现实的生产当事人的日常观念进行训导式的翻译。",
     "quote_lang": "zh", "prev": ["trinity-formula"], "next": [],
     "source": "S2b", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "political-emancipation", "label": "政治解放", "firstYear": 1844, "work": "论犹太人问题",
     "excerpt": "政治解放并不是人的解放的最后形式，它只是人的解放的一个历史阶段。",
     "quote_lang": "zh", "prev": ["religion-critique"], "next": [],
     "source": "S2a", "license": "TRANSLATION-CPC-PENDING"},
    {"id": "primitive-community", "label": "原始公社", "firstYear": 1877, "work": "摩尔根《古代社会》摘录",
     "excerpt": None, "quote_lang": None, "prev": ["social-formations"], "next": ["origin-family-state"],
     "source": "S5i", "license": "PUBLIC-WEB-FACT"},
]

# 城市行迹段（R4）：from/to 城市与起止年月；坐标由 CITY_COORDS 回填，未收录置 null 入 unresolved。
# reason ∈ 求学/流亡/疗养/赴会/任职/经商/兵役/迁居；年月取不到置 null。
NEW_ROUTE_SEGMENTS = [
    {"person": "marx", "from_city": "特里尔", "to_city": "波恩", "year": 1835, "month": 10,
     "reason": "求学", "source": "S5j", "license": "PUBLIC-WEB-FACT", "confidence": "medium"},
    {"person": "marx", "from_city": "波恩", "to_city": "柏林", "year": 1836, "month": 10,
     "reason": "求学", "source": "S5j", "license": "PUBLIC-WEB-FACT", "confidence": "low"},
    {"person": "marx", "from_city": "柏林", "to_city": "耶拿", "year": 1841, "month": 4,
     "reason": "求学", "source": "S1", "license": "DBPEDIA-BYSA", "confidence": "high"},
    {"person": "marx", "from_city": "耶拿", "to_city": "波恩", "year": 1841, "month": None,
     "reason": "迁居", "source": "S1", "license": "DBPEDIA-BYSA", "confidence": "medium"},
    {"person": "marx", "from_city": "波恩", "to_city": "科隆", "year": 1842, "month": 10,
     "reason": "任职", "source": "S5g", "license": "PUBLIC-WEB-FACT", "confidence": "low"},
    {"person": "marx", "from_city": "科隆", "to_city": "巴黎", "year": 1843, "month": 10,
     "reason": "流亡", "source": "S5c", "license": "PUBLIC-WEB-FACT", "confidence": "medium"},
    {"person": "marx", "from_city": "巴黎", "to_city": "布鲁塞尔", "year": 1845, "month": 2,
     "reason": "流亡", "source": "S5f", "license": "PUBLIC-WEB-FACT", "confidence": "low"},
    {"person": "marx", "from_city": "布鲁塞尔", "to_city": "科隆", "year": 1848, "month": 3,
     "reason": "赴会", "source": "S5f", "license": "PUBLIC-WEB-FACT", "confidence": "low"},
    {"person": "marx", "from_city": "科隆", "to_city": "巴黎", "year": 1849, "month": 6,
     "reason": "流亡", "source": "S5g", "license": "PUBLIC-WEB-FACT", "confidence": "low"},
    {"person": "marx", "from_city": "巴黎", "to_city": "伦敦", "year": 1849, "month": 8,
     "reason": "流亡", "source": "S5c", "license": "PUBLIC-WEB-FACT", "confidence": "medium"},
    {"person": "marx", "from_city": "伦敦", "to_city": "汉堡", "year": 1867, "month": 9,
     "reason": "赴会", "source": "S5e", "license": "PUBLIC-WEB-FACT", "confidence": "low"},
    {"person": "marx", "from_city": "伦敦", "to_city": "卡尔斯巴德", "year": None, "month": None,
     "reason": "疗养", "source": "S1", "license": "DBPEDIA-BYSA", "confidence": "low"},
    {"person": "engels", "from_city": "巴门（今伍珀塔尔）", "to_city": "不来梅", "year": 1838, "month": 8,
     "reason": "经商", "source": "S5f", "license": "PUBLIC-WEB-FACT", "confidence": "medium"},
    {"person": "engels", "from_city": "不来梅", "to_city": "柏林", "year": 1841, "month": 9,
     "reason": "兵役", "source": "S5f", "license": "PUBLIC-WEB-FACT", "confidence": "low"},
    {"person": "engels", "from_city": "柏林", "to_city": "曼彻斯特", "year": 1842, "month": 9,
     "reason": "任职", "source": "S5e", "license": "PUBLIC-WEB-FACT", "confidence": "medium"},
    {"person": "engels", "from_city": "曼彻斯特", "to_city": "科隆", "year": 1843, "month": 12,
     "reason": "赴会", "source": "S5e", "license": "PUBLIC-WEB-FACT", "confidence": "low"},
    {"person": "engels", "from_city": "科隆", "to_city": "巴黎", "year": 1844, "month": 8,
     "reason": "赴会", "source": "S5c", "license": "PUBLIC-WEB-FACT", "confidence": "medium"},
    {"person": "engels", "from_city": "巴黎", "to_city": "布鲁塞尔", "year": 1845, "month": None,
     "reason": "迁居", "source": "S5f", "license": "PUBLIC-WEB-FACT", "confidence": "low"},
    {"person": "engels", "from_city": "布鲁塞尔", "to_city": "巴黎", "year": 1849, "month": None,
     "reason": "流亡", "source": "S5f", "license": "PUBLIC-WEB-FACT", "confidence": "low"},
    {"person": "engels", "from_city": "巴黎", "to_city": "伯尔尼", "year": 1849, "month": None,
     "reason": "流亡", "source": "S5f", "license": "PUBLIC-WEB-FACT", "confidence": "low"},
    {"person": "engels", "from_city": "伯尔尼", "to_city": "曼彻斯特", "year": 1850, "month": 11,
     "reason": "任职", "source": "S5f", "license": "PUBLIC-WEB-FACT", "confidence": "low"},
    {"person": "engels", "from_city": "曼彻斯特", "to_city": "伦敦", "year": 1870, "month": 9,
     "reason": "迁居", "source": "S5f", "license": "PUBLIC-WEB-FACT", "confidence": "medium"},
]

# 未生成线段但列入城市登记表（坐标已核）；行程未核前不画边。
# 维也纳/布拉格坐标经 GeoNames(S7) 复核吻合，转 verified；芝加哥为世界史锚点城市入册。
ROUTE_CITY_REGISTRY = [
    {"city": c, "lon": CITY_COORDS[c][0], "lat": CITY_COORDS[c][1],
     "coordSource": CITY_COORDS[c][2], "verified": True}
    for c in ["特里尔", "波恩", "柏林", "耶拿", "巴黎", "布鲁塞尔", "伦敦", "曼彻斯特",
              "科隆", "维也纳", "布拉格", "汉堡", "芝加哥"]
]

NEW_UNRESOLVED = [
    {"kind": "route-year", "anchor": "维也纳 / 布拉格（马克思、恩格斯行程）",
     "reason": "三锚全缺：S1/S5 各可达页面未载两人赴维也纳、布拉格的行程；本轮不生成线段，城市仅入 cityRegistry。20261203 判定：维持未解，缺人名+时间+地点三锚；待公版年谱交叉",
     "source": "S1/S5", "confidence": "low"},
    {"kind": "route-year", "anchor": "伦敦→卡尔斯巴德疗养起止年月",
     "reason": "三锚：人名=马克思；地点=伦敦/卡尔斯巴德；时间缺——S1 仅记卡尔斯巴德疗养地名，1874/1875/1876 各次疗养月份无可达出处，year/month 置 null。20261203 判定：维持未解，缺年月锚；待公版书信年谱交叉",
     "source": "S1", "confidence": "low"},
    {"kind": "concept-excerpt", "anchor": "简单再生产 / 原始公社 摘录",
     "reason": "原始公社已锚定 S8/PG 33111（《家庭、私有制和国家的起源》），摘录句段仍未取入包；简单再生产对应《资本论》第二卷，本轮 PG 目录无对应公版件，quote 置 null。20261207 判定：维持未解，缺德/英公版原文附中译；待法务复核与资本论二卷公版源可达后补",
     "source": "S2b/S5i/S8", "confidence": "low"},
    {"kind": "world-context", "anchor": "1818—1895 世界史锚点为公版常识骨架",
     "reason": "S6 条目为教科书级通行史学年表，未取到在线公版编年史页；年份与城市待公版年表逐条复核，confidence 一律 low。20261203 判定：维持未解，缺公版编年史出处（书名·卷次·页）",
     "source": "S6", "confidence": "low"},
]


# =========================================================================== #
# 校验与产物生成
# =========================================================================== #

def _sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def _load_prior_timeline() -> dict | None:
    """读既有 timeline.json 供人工字段按 id 合并保留；缺失/损坏返回 None（幂等、可离线）。"""
    path = os.path.join(MARX_DIR, "timeline.json")
    if not os.path.exists(path):
        return None
    try:
        with open(path, "r", encoding="utf-8") as f:
            return json.load(f)
    except (OSError, json.JSONDecodeError):
        return None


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


def _city_geo(city):
    """城市 → (lon, lat, source)；未收录返回 (None, None, None)。"""
    if not city:
        return None, None, None
    row = CITY_COORDS.get(city)
    if not row:
        return None, None, None
    return row[0], row[1], row[2]


def _parse_month_day(text: str | None, year: int | None):
    """从句首「M 月 D 日 / M 月」解析 date 与 month；取不到返回 (None, None)。"""
    if not text or year is None:
        return None, None
    m = re.match(r"^\s*(\d+)\s*月\s*(\d+)\s*日", text)
    if m:
        month, day = int(m.group(1)), int(m.group(2))
        return f"{year:04d}-{month:02d}-{day:02d}", month
    m = re.match(r"^\s*(\d+)\s*月", text)
    if m:
        month = int(m.group(1))
        return f"{year:04d}-{month:02d}", month
    return None, None


def _title_detail(text: str):
    """拆标题（首句首段）与 detail（≤80 字）；超长截断加省略号。"""
    text = (text or "").strip()
    head = re.split(r"[。；]", text, maxsplit=1)[0]
    title = (head or text)[:24]
    detail = text if len(text) <= 80 else text[:79] + "…"
    return title, detail


def _slug(text: str) -> str:
    return re.sub(r"[^0-9A-Za-z一-鿿]+", "-", text).strip("-")[:40]


# 人工订正字段白名单（种子骨架与人工回源数据解耦，与 build-cpc-data.py 同一范式）。
# 适用条件：manual / manualSource 为预留人工标记位——条目上一旦出现即按 id 从既有产物
# 合并保留，缺省不回填、不剥回；脚本自身不生成这两个标记。种子骨架字段（year/title/detail
# 等）以种子为准；人工按出处订正过的条目，其订正值须同步进种子（见 NEW_WORLD 铁路/太平天国两行）。
TIMELINE_MANUAL_FIELDS = ("manual", "manualSource")


def build_timeline():
    """扁平时间轴记录：旧种子事件/著作逐条压平为记录，再追加世界史锚点与章节级著作。

    解耦口径：种子只重建骨架字段；白名单内人工标记按条目 id 从既有 timeline.json 合并
    保留，重跑 --update 不剥回。
    """
    records: list[dict] = []
    seen: set[str] = set()

    prior_doc = _load_prior_timeline()
    prior_by_id = {
        e.get("id"): e for e in prior_doc.get("entries", [])
        if isinstance(e, dict) and e.get("id")
    } if prior_doc else {}

    def add(rec: dict):
        if rec["id"] in seen:
            return
        seen.add(rec["id"])
        prior = prior_by_id.get(rec["id"])
        if prior:
            # 解耦：种子只写骨架字段；白名单内人工标记按 id 合并保留，种子不覆盖。
            for field in TIMELINE_MANUAL_FIELDS:
                if field in prior:
                    rec[field] = prior[field]
        records.append(rec)

    for row in merge_timeline_rows(TIMELINE_SEED, TIMELINE_R2_SEED):
        person, year = row["person"], row["year"]
        age = year - BIRTH_YEAR[person]
        city = _residence_city(person, year)
        lon, lat, _ = _city_geo(city)
        for i, ev in enumerate(row["events"]):
            date, month = _parse_month_day(ev.get("text"), year)
            title, detail = _title_detail(ev.get("text"))
            add({
                "id": f"{person}-{year}-ev{i}", "person": person, "year": year,
                "date": date, "month": month, "city": city, "lon": lon, "lat": lat,
                "title": title, "detail": detail, "work": None, "kind": "event",
                "age": age, "source": ev["source"], "confidence": ev["confidence"],
                "license": ev["license"],
            })
        for i, w in enumerate(row["works"]):
            title, detail = _title_detail(w["title"])
            add({
                "id": f"{person}-{year}-wk{i}", "person": person, "year": year,
                "date": None, "month": None, "city": city, "lon": lon, "lat": lat,
                "title": title, "detail": detail, "work": w["title"], "kind": "work",
                "age": age, "source": w["source"], "confidence": w.get("confidence", "medium"),
                "license": w["license"],
            })

    # 同期世界史锚点（kind=world）
    for year, date, city, title, detail, source, conf in NEW_WORLD:
        lon, lat, _ = _city_geo(city)
        add({
            "id": f"world-{year}-{_slug(title)}", "person": "world", "year": year,
            "date": date, "month": None, "city": city, "lon": lon, "lat": lat,
            "title": title, "detail": detail, "work": None, "kind": "world",
            "age": None, "source": source, "confidence": conf, "license": "HISTORY-CANON",
        })

    # 章节级著作记录（kind=章节）
    for person, year, title, work, source, license in NEW_SECTION_WORKS:
        city = _residence_city(person, year)
        lon, lat, _ = _city_geo(city)
        age = year - BIRTH_YEAR[person] if person in BIRTH_YEAR else None
        add({
            "id": f"{person}-{year}-sec-{_slug(title)}", "person": person, "year": year,
            "date": None, "month": None, "city": city, "lon": lon, "lat": lat,
            "title": title, "detail": title, "work": work, "kind": "章节",
            "age": age, "source": source, "confidence": "low", "license": license,
        })

    records.sort(key=lambda r: (r["year"] if r["year"] is not None else 0, r["id"]))
    # 顶层 note 属人工说明文案：既有产物已带 note 时原样保留，种子只在缺省时补默认值。
    prior_note = prior_doc.get("note") if prior_doc else None
    return {
        "schemaVersion": 2,
        "topic": "marx",
        "layer": "timeline",
        "note": prior_note or "扁平记录：event 生平事件 / work 著作 / 章节 选读件章节 / world 同期世界史锚点；age 脚本按生年计算；取不到的年月/坐标置 null 见 unresolved。",
        "persons": {p: {"birthYear": BIRTH_YEAR[p], "deathYear": (1883 if p == "marx" else 1895)} for p in BIRTH_YEAR},
        "entries": records,
    }


def check_timeline(doc, errs):
    entries = doc["entries"]
    years = set()
    event_count = work_count = world_count = 0
    license_tally: dict[str, int] = {}
    seen_ids: set[str] = set()
    for e in entries:
        where = f"timeline/{e['person']}/{e.get('year')}/{e.get('id')}"
        if e["id"] in seen_ids:
            errs.append(f"{where}: id 重复")
        seen_ids.add(e["id"])
        if e["person"] not in {"marx", "engels", "world"}:
            errs.append(f"{where}: person 非法 {e['person']!r}")
        if not _valid_year(e.get("year"), errs, where):
            continue
        years.add(e["year"])
        if e["kind"] == "event":
            event_count += 1
        elif e["kind"] == "work":
            work_count += 1
        elif e["kind"] == "world":
            world_count += 1
        elif e["kind"] != "章节":
            errs.append(f"{where}: kind 非法 {e['kind']!r}")
        _require_source(e, errs, where)
        if e.get("confidence") not in ALLOWED_CONFIDENCE:
            errs.append(f"{where}: confidence 非法 {e.get('confidence')!r}")
        license_tally[e["license"]] = license_tally.get(e["license"], 0) + 1
        if not str(e.get("title", "")).strip():
            errs.append(f"{where}: title 为空")
        if len(str(e.get("detail", ""))) > 80:
            errs.append(f"{where}: detail 超 80 字（{len(e['detail'])}）")
        if e["person"] in BIRTH_YEAR:
            if not isinstance(e.get("age"), int) or e["age"] != e["year"] - BIRTH_YEAR[e["person"]]:
                errs.append(f"{where}: age 非脚本计算值")
        else:
            if e.get("age") is not None:
                errs.append(f"{where}: world 记录 age 应为 null")
        lon, lat = e.get("lon"), e.get("lat")
        _valid_coord(lat, lon, errs, where)
        if e.get("date") is not None and not re.match(r"^\d{4}(-\d{2}){0,2}$", str(e["date"])):
            errs.append(f"{where}: date 格式非法 {e['date']!r}")
    present = {e["year"] for e in entries if e["person"] != "world"}
    for ky in KEY_YEARS:
        if ky not in present:
            errs.append(f"关键年 {ky} 无条目（见 unresolved）")
    if len(entries) < MIN_TIMELINE:
        errs.append(f"时间轴记录 {len(entries)} 低于下限 {MIN_TIMELINE}（赤字 {MIN_TIMELINE - len(entries)}）")
    return entries, years, event_count + work_count, work_count, license_tally


def _normalize_concept(c: dict) -> dict:
    """旧概念种子补 R4 别名；quote_lang/related 归一。"""
    excerpt = c.get("excerpt")
    quote_lang = c.get("quote_lang")
    if quote_lang is None:
        quote_lang = "zh" if excerpt else None
    prev, nxt = c.get("prev", []), c.get("next", [])
    return {
        "id": c["id"],
        "name": c.get("name") or c["label"],
        "label": c["label"],
        "first_work": c.get("first_work") or c["work"],
        "work": c["work"],
        "first_year": c.get("first_year") or c["firstYear"],
        "firstYear": c["firstYear"],
        "quote": excerpt,
        "excerpt": excerpt,
        "quote_lang": quote_lang,
        "related": prev + [x for x in nxt if x not in prev],
        "prev": prev,
        "next": nxt,
        "source": c["source"],
        "license": c["license"],
        "confidence": c.get("confidence", "medium"),
    }


def build_concepts():
    concepts = [_normalize_concept(c) for c in CONCEPT_SEED]
    concepts += [_normalize_concept(c) for c in NEW_CONCEPTS]
    # 双向链自动闭合：A.next 含 B ⇒ B.prev 补 A；反之亦然。
    by_id = {c["id"]: c for c in concepts}
    for c in concepts:
        for n in c["next"]:
            if c["id"] not in by_id[n]["prev"]:
                by_id[n]["prev"].append(c["id"])
        for p in c["prev"]:
            if c["id"] not in by_id[p]["next"]:
                by_id[p]["next"].append(c["id"])
    for c in concepts:
        c["related"] = c["prev"] + [x for x in c["next"] if x not in c["prev"]]
    concepts.sort(key=lambda c: (c["first_year"], c["id"]))
    return {
        "schemaVersion": 2,
        "topic": "marx",
        "layer": "concepts",
        "note": "概念地图力导向节点；prev/next 为概念 id 链，related 为两者合并；quote 为 null 表示摘录待补（见 unresolved）；quote_lang 本轮仅 zh（德/英公版原文不可达）。",
        "concepts": concepts,
    }


def check_concepts(doc, errs):
    concepts = doc["concepts"]
    ids = {c["id"] for c in concepts}
    license_tally: dict[str, int] = {}
    seen_ids: set[str] = set()
    if len(concepts) < MIN_CONCEPTS:
        errs.append(f"概念数 {len(concepts)} 低于下限 {MIN_CONCEPTS}")
    for c in concepts:
        where = f"concepts/{c['id']}"
        if c["id"] in seen_ids:
            errs.append(f"{where}: id 重复")
        seen_ids.add(c["id"])
        _require_source(c, errs, where)
        license_tally[c["license"]] = license_tally.get(c["license"], 0) + 1
        if not str(c.get("name", "")).strip():
            errs.append(f"{where}: name 为空")
        if not str(c.get("first_work", "")).strip():
            errs.append(f"{where}: first_work 为空")
        if not isinstance(c.get("first_year"), int) or not (YEAR_LO <= c["first_year"] <= YEAR_HI):
            errs.append(f"{where}: first_year 越界 {c.get('first_year')!r}")
        if c.get("quote_lang") not in ALLOWED_QUOTE_LANG:
            errs.append(f"{where}: quote_lang 非法 {c.get('quote_lang')!r}")
        for ref in c.get("prev", []) + c.get("next", []):
            if ref not in ids:
                errs.append(f"{where}: 悬空概念 id {ref!r}")
        if not c.get("prev") and not c.get("next"):
            errs.append(f"{where}: 孤立概念（prev/next 两端皆空）")
        if c.get("quote") is not None and not str(c["quote"]).strip():
            errs.append(f"{where}: quote 为空串；无摘录应置 null")
        if c.get("quote") is None and c.get("quote_lang") is not None:
            errs.append(f"{where}: quote 为 null 时 quote_lang 应置 null")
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
    segments = []
    for i, r in enumerate(NEW_ROUTE_SEGMENTS):
        flon, flat, _ = _city_geo(r["from_city"])
        tlon, tlat, _ = _city_geo(r["to_city"])
        segments.append({
            "id": f"route-{r['person']}-{i}",
            "person": r["person"],
            "from_city": r["from_city"], "to_city": r["to_city"],
            "from_lon": flon, "from_lat": flat, "to_lon": tlon, "to_lat": tlat,
            "year": r["year"], "month": r["month"], "reason": r["reason"],
            "source": r["source"], "license": r["license"], "confidence": r["confidence"],
        })
    return {
        "schemaVersion": 2,
        "topic": "marx",
        "layer": "routes",
        "note": "城市行迹段；马克思暖金实线 / 恩格斯铜虚线；巴黎·布鲁塞尔·伦敦为两人交汇点；坐标 null 跳过不画断线；cityRegistry 登记行程未核城市，不生成线段。",
        "cityRegistry": ROUTE_CITY_REGISTRY,
        "routes": segments,
    }


def check_routes(doc, errs):
    routes = doc["routes"]
    license_tally: dict[str, int] = {}
    per_person = {"marx": 0, "engels": 0}
    valid_coord = {"marx": 0, "engels": 0}
    places_by_person = {"marx": set(), "engels": set()}
    for r in routes:
        where = f"routes/{r['person']}/{r['from_city']}->{r['to_city']}"
        if r["person"] not in per_person:
            errs.append(f"{where}: person 非法 {r['person']!r}")
            continue
        _require_source(r, errs, where)
        license_tally[r["license"]] = license_tally.get(r["license"], 0) + 1
        per_person[r["person"]] += 1
        for tag, lon, lat in (("from", r.get("from_lon"), r.get("from_lat")),
                              ("to", r.get("to_lon"), r.get("to_lat"))):
            ok = _valid_coord(lat, lon, errs, where + f".{tag}")
            if ok is True and tag == "to":
                valid_coord[r["person"]] += 1
        places_by_person[r["person"]].add(r["from_city"])
        places_by_person[r["person"]].add(r["to_city"])
        _valid_year(r.get("year"), errs, where + ".year")
        if r.get("reason") is not None and r["reason"] not in ALLOWED_ROUTE_REASON:
            errs.append(f"{where}: reason 非法 {r['reason']!r}")
        if r.get("month") is not None and not (1 <= r["month"] <= 12):
            errs.append(f"{where}: month 越界 {r['month']!r}")
    if len(routes) < MIN_ROUTES:
        errs.append(f"行迹段 {len(routes)} 低于下限 {MIN_ROUTES}")
    if valid_coord["marx"] < MIN_MARX_ROUTES:
        errs.append(f"马克思有效坐标行迹段 {valid_coord['marx']} 低于下限 {MIN_MARX_ROUTES}")
    if valid_coord["engels"] < MIN_ENGELS_ROUTES:
        errs.append(f"恩格斯有效坐标行迹段 {valid_coord['engels']} 低于下限 {MIN_ENGELS_ROUTES}")
    cross = places_by_person["marx"] & places_by_person["engels"]
    for expected in ["巴黎", "布鲁塞尔", "伦敦"]:
        if expected not in cross:
            errs.append(f"交汇点 {expected} 未在两人行迹中同时出现")
    registry = {c["city"] for c in doc.get("cityRegistry", [])}
    for expected in ["特里尔", "波恩", "柏林", "耶拿", "巴黎", "布鲁塞尔", "伦敦",
                     "曼彻斯特", "科隆", "维也纳", "布拉格", "汉堡"]:
        if expected not in registry and expected not in (places_by_person["marx"] | places_by_person["engels"]):
            errs.append(f"城市链缺 {expected}")
    return routes, license_tally, sorted(cross)


def build_unresolved_rows():
    return UNRESOLVED_SEED + NEW_UNRESOLVED


def license_archive_state() -> str:
    """DBpedia 许可原文存档是否落盘：已落 / 待法务。

    存档随离线快照目录走（_latest_snapshot），与 S1 快照同目录；快照缺失返回待法务，
    scan_data 记 ERR 门禁。
    """
    try:
        snap = _latest_snapshot(MARX_PREFIX)
    except SystemExit:
        return "待法务"
    return "已落" if (snap / LICENSE_ARCHIVE_NAME).exists() else "待法务"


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
        if s["license"] == "DBPEDIA-BYSA":
            lines.append(f"- 许可原文存档：`{snap_rel}/{LICENSE_ARCHIVE_NAME}`（CC BY-SA 3.0 deed 关键段 + DBpedia About 句逐字；版本分歧与商用放行待法务，详见 `docs/台账-数据源许可.md` 条目 S-15）")
        if sid == "S8":
            lines.append("- 公版锚点清单（11 件；未取摘录入包）：")
            lines.append("")
            lines.append("| PG ID | 语种 | 著作 | 字节 | sha256 | 锚点 | URL |")
            lines.append("| --- | --- | --- | --- | --- | --- | --- |")
            for a in PG_ANCHORS:
                lines.append(f"| {a['pgId']} | {a['lang']} | {a['title']} | {a['bytes']} | `{a['sha256']}` | {a['anchor']} | {a['url']} |")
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

    # BY-SA 落库前置：用到 DBpedia 事实就必须有许可原文存档；缺存档门禁 FAIL，不许只写短码。
    lic_state = license_archive_state()
    if "DBPEDIA-BYSA" in license_dist and lic_state != "已落":
        errs.append(f"DBPEDIA-BYSA 条目已入库但缺许可原文存档 {LICENSE_ARCHIVE_NAME}（待法务回源前禁入库）")

    counts = {
        "years": len(years),
        "events": ev_n,
        "works": wk_n,
        "concepts": len(concepts),
        "routes": len(routes),
        "unresolved": len(un),
        "license": lic_state,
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
            print(f"MARX-DATA: FAIL（年份 {counts['years']} / 事件 {counts['events']} / 著作 {counts['works']} / 概念 {counts['concepts']} / 行迹 {counts['routes']} / 未解 {counts['unresolved']} / 许可 {counts['license']}；{len(errs)} 项未过，产物已落盘并在清单标记）")
            return 1
        print(f"MARX-DATA: OK（年份 {counts['years']} / 事件 {counts['events']} / 著作 {counts['works']} / 概念 {counts['concepts']} / 行迹 {counts['routes']} / 未解 {counts['unresolved']} / 许可 {counts['license']}）")
        return 0

    built = build_manifest(docs, counts, license_dist, counts["crossPoints"], validation)
    compare_manifest(manifest_on_disk(), built, errs)
    if errs:
        for e in errs:
            print("ERR: " + e)
        print(f"MARX-DATA: FAIL（年份 {counts['years']} / 事件 {counts['events']} / 著作 {counts['works']} / 概念 {counts['concepts']} / 行迹 {counts['routes']} / 未解 {counts['unresolved']} / 许可 {counts['license']}；{len(errs)} 项未过）")
        return 1
    print(f"MARX-DATA: OK（年份 {counts['years']} / 事件 {counts['events']} / 著作 {counts['works']} / 概念 {counts['concepts']} / 行迹 {counts['routes']} / 未解 {counts['unresolved']} / 许可 {counts['license']}）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
