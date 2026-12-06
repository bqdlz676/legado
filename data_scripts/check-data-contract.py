#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""数据契约合规闸（check-data-contract.py）。

把冻结的数据 schema 契约变成可机械执行的闸：扫描 ``app/src/main/assets/`` 现有数据文件，
按表归类后逐项判：字段对齐 / 必填列空值 / 枚举合法 / source 与 confidence 存在 /
落位路径与契约第四节一致。

为什么内置契约而不是读 md（注释即契约说明，勿删）：
  契约文件 ``落文-数据schema-契约.md`` 不在仓库内，CI 拿不到外部路径；字段名、类型、枚举、
  必填/可空逐表落到下方 ``TABLES`` / ``ENUMS`` 常量。内置后由
  ``check-data-contract.py --verify-spec <md路径>`` 与磁盘 md 逐表对照，漂移即报错，
  保证内置常量不脱离冻结版（契约 §一「字段名不可变」、卷首「唯一字段基线」）。

只读约束：全部文件以只读方式打开，不回写、不生成派生数据文件；纯标准库；不联网。

判级口径：
  FAIL  违反冻结 schema：字段缺失 / 必填空值 / 枚举非法 / source 或 confidence 缺失
        （契约卷首：所有数据文件必须带 source 与 confidence 标签）。
  WARN  落位不符（``--legacy-flat`` 下降为 WARN，现状平铺是历史遗留，迁移是后续单；
        但落位不符文件数始终统计，让迁移量可见）；未登记到契约注册表的辅助文件；
        二进制词库无法逐行解析。
  SKIP  基础设施 / 视觉资源（字体、图片、WebView 壳、默认配置等），不属数据契约面。

退出码：0=PASS | 1=FAIL | 2=参数错

用法（仓库根）：
  python3 data_scripts/check-data-contract.py
  python3 data_scripts/check-data-contract.py --json
  python3 data_scripts/check-data-contract.py --table person
  python3 data_scripts/check-data-contract.py --legacy-flat
  python3 data_scripts/check-data-contract.py --verify-spec ../落文-数据schema-契约.md
"""
from __future__ import annotations

import argparse
import csv
import json
import os
import re
import sys

# ---------------------------------------------------------------------------
# 内置冻结契约（来源：落文-数据schema-契约.md 冻结版 v1）
# 字段名不可自行发明；下表逐表对应该 md 第一节 / 第二节。
# ---------------------------------------------------------------------------

CONTRACT_VERSION = "v1 冻结版"
CONTRACT_MD_NAME = "落文-数据schema-契约.md"

# 枚举白名单（契约第一节各表括号内取值）。
ENUMS = {
    # place_entity.type：点 | 面（契约 §一 place_entity）
    "place_type": {"点", "面"},
    # place_entity.tier：1 遗址实测 | 2 CHGIS 考证 | 3 文献推定（契约 §一 place_entity）
    "tier": {"1", "2", "3"},
    # person_relation.relation_type（契约 §一 person_relation）
    "relation_type": {
        "teacher_of", "student_of", "father_of", "son_of",
        "colleague", "friend", "enemy", "killed_by",
    },
    # 全局置信度三档（契约卷首 + §三 三来源交叉打分）
    "confidence": {"high", "medium", "low"},
    # campaign.armies[].type（契约 §一 campaign）
    "army_type": {"elite", "regular", "militia", "cavalry"},
    # 异体字 reason 前缀（契约 §二 异体字）
    "variant_reason": ("避讳·", "异体", "俗字", "简化"),
    # 职官表 kind 枚举（2026-12-03 制度实体表）
    "office_kind": {"civil", "military", "eunuch", "local", "central", "honor"},
    # 刑律表 kind 枚举（2026-12-03 制度实体表）
    "statute_kind": {"statute", "ordinance", "precedent", "punishment"},
    # 礼制表 kind 枚举（2026-12-03 新四域制度实体表）：五礼类目。
    "rites_kind": {"祭祀", "朝仪", "婚丧", "军礼", "宾礼"},
    # 服饰表 kind 枚举：首服 / 衣裳 / 足服 / 佩饰 / 发饰六类。
    "costume_kind": {"冠", "衣", "裳", "履", "佩", "发饰"},
    # 兵制表 kind 枚举：征兵方式 / 编制层级 / 军官职级 / 军需装备六类。
    "military_system_kind": {"征兵", "府兵", "卫所", "募兵", "军阶", "军需"},
    # 选举表 kind 枚举：科目 / 学校 / 铨选 / 荐举 / 武举 / 荫补六类。
    "selection_kind": {"科目", "学校", "铨选", "荐举", "武举", "荫补"},
}

# 表契约：fields 为契约列顺序；required 为必填列（空值即 FAIL）；
# needs_source / needs_confidence 对应卷首「必须带 source 与 confidence」。
TABLES = {
    "place_entity": {
        "label": "地名实体",
        # 朝代/说明/geometry/seat 四列是 v1 之后新增的实列（今址参考层与三源置信需要），
        # 过去只在其 FILE_REGISTRY::cols 里落位、未进表定义，导致每次跑闸都报 FIELD-EXTRA；
        # 为什么补在这里：表定义是「这张表允许有哪些列」的唯一定义处，漏登记就会把正常列判成脏列。
        "fields": ["id", "name", "type", "coord|geometry", "tier",
                   "start", "end", "aliases", "source", "confidence",
                   "朝代", "说明", "上级", "seat"],
        "required": ["id", "name", "source", "confidence"],
        "needs_source": True,
        "needs_confidence": True,
        "enum_cols": {"type": "place_type", "tier": "tier", "confidence": "confidence"},
    },
    "place_name": {
        "label": "地名沿革名",
        "fields": ["name", "place_id", "time_start", "time_end", "dynasty",
                   "上级", "source", "confidence"],
        "required": ["name", "place_id", "source", "confidence"],
        "needs_source": True,
        "needs_confidence": True,
        "enum_cols": {"confidence": "confidence"},
    },
    "person": {
        "label": "人物",
        "fields": ["id", "本名", "aliases", "生", "卒", "身份", "国别",
                    "source", "confidence"],
        "required": ["id", "本名", "source", "confidence"],
        "needs_source": True,
        "needs_confidence": True,
        "enum_cols": {"confidence": "confidence"},
    },
    "person_relation": {
        "label": "人物关系",
        "fields": ["from_person_id", "to_person_id", "relation_type", "source"],
        "required": ["from_person_id", "to_person_id", "relation_type", "source"],
        "needs_source": True,
        "needs_confidence": False,
        "enum_cols": {"relation_type": "relation_type"},
    },
    "person_route": {
        "label": "人物足迹",
        "fields": ["person_id", "place_id", "place_name", "lat", "lng",
                   "year", "event", "source"],
        "required": ["person_id", "place_id", "place_name", "source"],
        "needs_source": True,
        "needs_confidence": False,
        "enum_cols": {},
    },
    "era": {
        "label": "王公纪年",
        "fields": ["名", "谥庙号", "在位start", "在位end", "国别",
                   "source", "confidence"],
        "required": ["名", "在位start", "在位end", "国别", "source", "confidence"],
        "needs_source": True,
        "needs_confidence": True,
        "enum_cols": {"confidence": "confidence"},
    },
    "campaign": {
        "label": "战役",
        "fields": ["id", "title", "era", "context", "terrainFocus", "heightMap",
                   "duration", "victory", "sides", "diplomacy", "armies",
                   "events", "phases", "source", "confidence"],
        "required": ["id", "title", "era", "context", "terrainFocus",
                     "victory", "sides", "armies", "source", "confidence"],
        "needs_source": True,
        "needs_confidence": True,
        "enum_cols": {},  # 嵌套枚举在 JSON 校验器内单独判 army.type
    },
    "route": {
        "label": "预设路线",
        "fields": ["名称", "年代", "路径", "出处", "source", "confidence"],
        "required": ["名称", "年代", "路径", "出处", "source", "confidence"],
        "needs_source": True,
        "needs_confidence": True,
        "enum_cols": {"confidence": "confidence"},
    },
    "dict_char": {
        "label": "字典（字头）",
        "fields": ["字头", "读音", "释义", "部首", "笔画", "source"],
        "required": ["字头", "释义", "source"],
        "needs_source": True,
        "needs_confidence": False,  # §二字典未列 confidence；卷首全局标签在辅助表另计
        "enum_cols": {},
    },
    "dict_word": {
        "label": "词库",
        "fields": ["词", "拼音", "释义", "source"],
        "required": ["词", "释义", "source"],
        "needs_source": True,
        "needs_confidence": False,
        "enum_cols": {},
    },
    "variant": {
        "label": "异体字",
        "fields": ["variant", "standard", "reason"],
        "required": ["variant", "standard", "reason"],
        "needs_source": False,
        "needs_confidence": False,
        "enum_cols": {},
    },
    "glyph": {
        "label": "字源",
        "fields": ["char", "oracle", "bronze", "seal", "clerical", "regular"],
        "required": ["char"],
        "needs_source": False,
        "needs_confidence": False,
        "enum_cols": {},
    },
    "anomaly_source": {
        "label": "异象史源",
        "fields": ["anomalyId", "bookName", "sectionName", "lineNo", "quote",
                   "sourceResolved", "fallbackReason"],
        "required": ["anomalyId", "bookName", "sectionName", "lineNo", "quote",
                     "sourceResolved"],
        "needs_source": False,
        "needs_confidence": False,
        "enum_cols": {},
        # sourceResolved=false 为兜底行：bookName/sectionName/lineNo/quote 留空合法，
        # 改要求 fallbackReason 非空；有源行四字段必填。
        "fallback_rows": True,
    },
    # 职官制度实体表（2026-12-03）：7 列沿用名物表口径；book 列即出处锚点，
    # 无独立 source 列，故 needs_source=False；confidence 仍为全局必填标签。
    "office": {
        "label": "职官制度实体",
        "fields": ["name", "alias", "kind", "gloss", "book", "line", "confidence"],
        "required": ["name", "book", "line", "confidence"],
        "needs_source": False,
        "needs_confidence": True,
        "enum_cols": {"kind": "office_kind", "confidence": "confidence"},
    },
    "statute": {
        "label": "刑律制度实体",
        "fields": ["name", "alias", "kind", "gloss", "book", "line", "confidence"],
        "required": ["name", "book", "line", "confidence"],
        "needs_source": False,
        "needs_confidence": True,
        "enum_cols": {"kind": "statute_kind", "confidence": "confidence"},
    },
    # 礼制 / 服饰 / 兵制 / 选举四张新制度实体表（2026-12-03）：7 列沿用名物表口径；
    # book 列即出处锚点，无独立 source 列，故 needs_source=False；confidence 必填。
    "rites": {
        "label": "礼制制度实体",
        "fields": ["name", "alias", "kind", "gloss", "book", "line", "confidence"],
        "required": ["name", "book", "line", "confidence"],
        "needs_source": False,
        "needs_confidence": True,
        "enum_cols": {"kind": "rites_kind", "confidence": "confidence"},
    },
    "costume": {
        "label": "服饰制度实体",
        "fields": ["name", "alias", "kind", "gloss", "book", "line", "confidence"],
        "required": ["name", "book", "line", "confidence"],
        "needs_source": False,
        "needs_confidence": True,
        "enum_cols": {"kind": "costume_kind", "confidence": "confidence"},
    },
    "military_system": {
        "label": "兵制制度实体",
        "fields": ["name", "alias", "kind", "gloss", "book", "line", "confidence"],
        "required": ["name", "book", "line", "confidence"],
        "needs_source": False,
        "needs_confidence": True,
        "enum_cols": {"kind": "military_system_kind", "confidence": "confidence"},
    },
    "selection": {
        "label": "选举制度实体",
        "fields": ["name", "alias", "kind", "gloss", "book", "line", "confidence"],
        "required": ["name", "book", "line", "confidence"],
        "needs_source": False,
        "needs_confidence": True,
        "enum_cols": {"kind": "selection_kind", "confidence": "confidence"},
    },
    # 方剂实体表（2026-12-03 医域单）：8 列平铺于 entity/；book/line 为回源锚点，
    # indication/usage 可空（缺主治/用法降 medium/low），confidence 必填。
    "prescription": {
        "label": "方剂实体",
        "fields": ["name", "indication", "composition", "usage", "book", "line",
                   "excerpt", "confidence"],
        "required": ["name", "composition", "book", "line", "excerpt", "confidence"],
        "needs_source": False,
        "needs_confidence": True,
        "enum_cols": {"confidence": "confidence"},
    },
    # 度量衡表（2026-12-03 非文本域单）：value_in_base 必须能被 note 里的测值复算，
    # 所以 note 必填；kind 五值限定域内语义，防止把「时辰」塞进 length。
    "measure": {
        "label": "度量衡换算",
        "fields": ["name", "kind", "dynasty", "value_in_base", "base_unit", "note", "confidence"],
        "required": ["name", "kind", "value_in_base", "base_unit", "note", "confidence"],
        "needs_source": False,
        "needs_confidence": True,
        "enum_cols": {"confidence": "confidence"},
    },
    # 货币表（同上单）：起止年可空（纪年不可考不许臆造），但 ratio_note 必填——
    # 没有换算关系的货币条目对消费侧无用，宁可进未解。
    "currency": {
        "label": "货币",
        "fields": ["name", "dynasty", "start_year", "end_year", "material", "unit",
                   "ratio_note", "confidence"],
        "required": ["name", "dynasty", "material", "unit", "ratio_note", "confidence"],
        "needs_source": False,
        "needs_confidence": True,
        "enum_cols": {"confidence": "confidence"},
    },
    # 历法五表（2026-12-03 历法单）：纯计算产物，无 book/line 锚点；
    # 但每一行都必须能被 build-calendar-tables.py 按同一算法重算，故 needs_source=False。
    "ganzhi_days": {
        "label": "干支日",
        "fields": ["date", "ganzhi_day", "weekday", "julian_day"],
        "required": ["date", "ganzhi_day", "weekday", "julian_day"],
        "needs_source": False,
        "needs_confidence": False,
        "enum_cols": {},
    },
    "ganzhi_years": {
        "label": "干支年",
        "fields": ["year", "ganzhi_year", "zodiac", "era_ref"],
        "required": ["year", "ganzhi_year", "zodiac"],
        "needs_source": False,
        "needs_confidence": False,
        "enum_cols": {},
    },
    "solar_terms": {
        "label": "二十四节气",
        "fields": ["year", "term", "datetime_local", "lon_sun"],
        "required": ["year", "term", "datetime_local", "lon_sun"],
        "needs_source": False,
        "needs_confidence": False,
        "enum_cols": {},
    },
    "new_moons": {
        "label": "朔望",
        "fields": ["datetime_local", "lunation_index", "synodic_month_len"],
        "required": ["datetime_local", "lunation_index", "synodic_month_len"],
        "needs_source": False,
        "needs_confidence": False,
        "enum_cols": {},
    },
    "shushu_tables": {
        "label": "术数对照",
        "fields": ["kind", "key", "value", "note"],
        "required": ["kind", "key", "value"],
        "needs_source": False,
        "needs_confidence": False,
        "enum_cols": {},
    },
}

# 契约第四节落位（md §四）：目录 → 应在该目录下的登记文件名。
LOCATION_RULES = {
    "map/": ["place_entity.txt", "place_name.txt", "powers.js", "powers_poly.js",
             "cities.js", "rivers.js"],
    "map/campaigns/": [],
    "map/routes/": [],
    "map/heightmaps/": [],
    "dict/": ["char_dict.txt", "char_shuowen.txt", "char_usage.txt", "zh_ci", "en_dict"],
    "people/": ["person_core.txt", "person.txt", "person_alias.txt",
                "person_relation", "person_route"],
    "books/": ["cn/", "en/"],
    "anomaly/": ["sources.tsv"],
}

# 文件注册表：assets 相对路径 → 表 / 类型 / 物理列映射。
# cols: 契约字段名 → 物理列下标（0 起）；未登记物理列即为额外列（WARN FIELD-EXTRA）。
# 说明：现状物理列与契约逻辑列存在历史增列，映射按现有表头逐列对牢，不猜语义。
FILE_REGISTRY = [
    {
        "path": "place_entity.txt", "table": "place_entity", "kind": "tsv",
        "expect_dir": "map/",
        "cols": {"id": 0, "name": 2, "type": 1, "coord": "3,4", "tier": 8,
                 "start": 5, "end": 6, "aliases": 10, "source": 13,
                 "confidence": 15, "朝代": 7, "说明": 9, "geometry": 11,
                 "上级": 12, "seat": 14},
        "physical_cols": 16,
    },
    {
        "path": "place_name.txt", "table": "place_name", "kind": "tsv",
        "expect_dir": "map/",
        "cols": {"name": 0, "place_id": 1, "time_start": 2, "time_end": 3,
                 "dynasty": 4, "上级": 6, "source": 7, "confidence": 8},
        "physical_cols": 9,
    },
    {
        "path": "person_core.txt", "table": "person", "kind": "tsv",
        "expect_dir": "people/",
        "cols": {"id": 0, "本名": 1, "生": 3, "卒": 4, "身份": 5,
                 "国别": 7, "source": 8, "confidence": 9},
        # aliases 不在本表：别名字面由 people/person_l1.txt 与 person_alias.txt 承载，
        # 本表的 zi/hao/fief 是字号封号，语义不等于别名，不许硬映射成 aliases。
        "field_delegated": {"aliases": "people/person_l1.txt"},
        "physical_cols": 14,
    },
    {
        "path": "person.txt", "table": "person", "kind": "tsv",
        "expect_dir": "people/",
        "cols": {"本名": 0, "aliases": 1, "生": 2, "卒": 3, "国别": 4, "身份": 5},
        "physical_cols": 6,
        "no_source_confidence": True,  # 历史兜底索引，未带标签列
        # 兜底索引定位：id/source/confidence 由契约主表 people/person_l1.txt 提供。
        # 不许往这张 88,578 行的 CBDB 兜底表里补标签——CBA 源头是 CC BY-NC，补标签等于伪造出处。
        "field_delegated": {"id": "people/person_l1.txt",
                            "source": "people/person_l1.txt",
                            "confidence": "people/person_l1.txt"},
    },
    {
        "path": "person_alias.txt", "table": "person", "kind": "tsv",
        "expect_dir": "people/",
        "cols": {"本名": 1, "aliases": 0, "国别": 3},
        "physical_cols": 6,
        "aux": True,
    },
    {
        "path": "person_dup.txt", "table": "person", "kind": "tsv",
        "expect_dir": "people/",
        "cols": {"本名": 0, "生": 1, "卒": 2, "国别": 3, "身份": 4, "aliases": 6},
        "physical_cols": 7,
        "aux": True,
    },
    {
        "path": "person_l1.txt", "table": "person", "kind": "tsv",
        "expect_dir": "people/",
        "cols": {"本名": 0, "身份": 9, "国别": 8},
        "physical_cols": 11,
        "aux": True,
    },
    {
        "path": "person_terms.txt", "table": "person", "kind": "wordlist",
        "expect_dir": "people/",
        "cols": {"本名": 0},
        "physical_cols": 1,
        "aux": True,
    },
    {
        "path": "princes.txt", "table": "era", "kind": "tsv",
        "expect_dir": "people/",
        "cols": {"名": 1, "在位start": 2, "国别": 0},
        "physical_cols": 5,
        "aux": True,
    },
    {
        "path": "char_dict.txt", "table": "dict_char", "kind": "tsv",
        "expect_dir": "dict/",
        "cols": {"字头": 0, "读音": 1, "部首": 2, "笔画": 3, "释义": 4,
                 "source": 5, "confidence": 6},
        "physical_cols": 7,
    },
    {
        "path": "char_shuowen.txt", "table": "dict_char", "kind": "tsv",
        "expect_dir": "dict/",
        "cols": {"字头": 0, "释义": 1, "source": 4, "confidence": 5},
        "physical_cols": 6,
        "aux": True,
    },
    {
        "path": "char_usage.txt", "table": "dict_char", "kind": "tsv",
        "expect_dir": "dict/",
        "cols": {"字头": 0, "释义": 2, "source": 3, "confidence": 4},
        "physical_cols": 5,
        "aux": True,
    },
    {
        "path": "char_pinyin.txt", "table": "dict_char", "kind": "tsv",
        "expect_dir": "dict/",
        "cols": {"字头": 0, "读音": 1, "source": 2, "confidence": 3},
        "physical_cols": 4,
        "aux": True,
    },
    {
        "path": "allusion.txt", "table": "dict_word", "kind": "tsv",
        "expect_dir": "dict/",
        "cols": {"词": 0, "拼音": 1, "释义": 2, "source": 3, "confidence": 4},
        "physical_cols": 5,
    },
    {
        "path": "era.json", "table": "era", "kind": "json-array",
        "expect_dir": "people/",
    },
    {
        "path": "map/routes/routes.json", "table": "route", "kind": "route-json",
        "expect_dir": "map/routes/",
    },
    # 地理辅助表（契约 place_entity 的旧版/外文/几何派生层，字段子集，AUX 降级 WARN）。
    {
        "path": "place.txt", "table": "place_entity", "kind": "tsv",
        "expect_dir": "map/",
        "cols": {"name": 0, "释义": 1, "今地": 2},
        "physical_cols": 3, "aux": True,
    },
    {
        "path": "world_place.txt", "table": "place_entity", "kind": "tsv",
        "expect_dir": "map/",
        "cols": {"name": 0, "lat": 1, "lng": 2},
        "physical_cols": 5, "aux": True,
    },
    {
        "path": "world_place_en.txt", "table": "place_entity", "kind": "tsv",
        "expect_dir": "map/",
        "cols": {"name": 0},
        "physical_cols": 2, "aux": True,
    },
    {
        "path": "place_geo.json", "table": "place_entity", "kind": "json-aux",
        "expect_dir": "map/",
    },
    # OpenCC 简繁对照（异体字表的历史来源层，reason 列缺失，AUX 降级 WARN）。
    {
        "path": "st.txt", "table": "variant", "kind": "tsv",
        "expect_dir": "dict/",
        "cols": {"standard": 0, "variant": 1},
        "physical_cols": 2, "aux": True,
    },
    {
        "path": "ts.txt", "table": "variant", "kind": "tsv",
        "expect_dir": "dict/",
        "cols": {"variant": 0, "standard": 1},
        "physical_cols": 2, "aux": True,
    },
    {
        "path": "anomaly/sources.tsv", "table": "anomaly_source", "kind": "tsv",
        "expect_dir": "anomaly/",
        "cols": {"anomalyId": 0, "bookName": 1, "sectionName": 2, "lineNo": 3,
                 "quote": 4, "sourceResolved": 5, "fallbackReason": 6},
        "physical_cols": 7,
    },

    # 职官 / 刑律制度实体表（2026-12-03）：7 列平铺于 entity/，与名物表同口径。
    {
        "path": "entity/office.tsv", "table": "office", "kind": "tsv",
        "cols": {"name": 0, "alias": 1, "kind": 2, "gloss": 3, "book": 4,
                 "line": 5, "confidence": 6},
        "physical_cols": 7,
    },
    {
        "path": "entity/statute.tsv", "table": "statute", "kind": "tsv",
        "cols": {"name": 0, "alias": 1, "kind": 2, "gloss": 3, "book": 4,
                 "line": 5, "confidence": 6},
        "physical_cols": 7,
    },
    # 礼制 / 服饰 / 兵制 / 选举新四域制度实体表（2026-12-03）：7 列平铺于 entity/，
    # 与 office/statute 同口径；unresolved 台账不入文件注册表（AUX 降级由扫描器跳过）。
    {
        "path": "entity/rites.tsv", "table": "rites", "kind": "tsv",
        "cols": {"name": 0, "alias": 1, "kind": 2, "gloss": 3, "book": 4,
                 "line": 5, "confidence": 6},
        "physical_cols": 7,
    },
    {
        "path": "entity/costume.tsv", "table": "costume", "kind": "tsv",
        "cols": {"name": 0, "alias": 1, "kind": 2, "gloss": 3, "book": 4,
                 "line": 5, "confidence": 6},
        "physical_cols": 7,
    },
    {
        "path": "entity/military_system.tsv", "table": "military_system", "kind": "tsv",
        "cols": {"name": 0, "alias": 1, "kind": 2, "gloss": 3, "book": 4,
                 "line": 5, "confidence": 6},
        "physical_cols": 7,
    },
    {
        "path": "entity/selection.tsv", "table": "selection", "kind": "tsv",
        "cols": {"name": 0, "alias": 1, "kind": 2, "gloss": 3, "book": 4,
                 "line": 5, "confidence": 6},
        "physical_cols": 7,
    },
    # 方剂表（2026-12-03 医域单）：8 列；indication/usage 可空，其余列逐列对牢。
    {
        "path": "entity/prescription.tsv", "table": "prescription", "kind": "tsv",
        "cols": {"name": 0, "indication": 1, "composition": 2, "usage": 3,
                 "book": 4, "line": 5, "excerpt": 6, "confidence": 7},
        "physical_cols": 8,
    },
    # 度量衡 / 货币（2026-12-03 非文本域单）
    {
        "path": "entity/measure.tsv", "table": "measure", "kind": "tsv",
        "cols": {"name": 0, "kind": 1, "dynasty": 2, "value_in_base": 3,
                 "base_unit": 4, "note": 5, "confidence": 6},
        "physical_cols": 7,
    },
    {
        "path": "entity/currency.tsv", "table": "currency", "kind": "tsv",
        "cols": {"name": 0, "dynasty": 1, "start_year": 2, "end_year": 3,
                 "material": 4, "unit": 5, "ratio_note": 6, "confidence": 7},
        "physical_cols": 8,
    },
    # 历法五表（2026-12-03 历法单）：无 book/line，逐列对牢即可
    {
        "path": "calendar/ganzhi_days.tsv", "table": "ganzhi_days", "kind": "tsv",
        "cols": {"date": 0, "ganzhi_day": 1, "weekday": 2, "julian_day": 3},
        "physical_cols": 4,
    },
    {
        "path": "calendar/ganzhi_years.tsv", "table": "ganzhi_years", "kind": "tsv",
        "cols": {"year": 0, "ganzhi_year": 1, "zodiac": 2, "era_ref": 3},
        "physical_cols": 4,
    },
    {
        "path": "calendar/solar_terms.tsv", "table": "solar_terms", "kind": "tsv",
        "cols": {"year": 0, "term": 1, "datetime_local": 2, "lon_sun": 3},
        "physical_cols": 4,
    },
    {
        "path": "calendar/new_moons.tsv", "table": "new_moons", "kind": "tsv",
        "cols": {"datetime_local": 0, "lunation_index": 1, "synodic_month_len": 2},
        "physical_cols": 3,
    },
    {
        "path": "calendar/shushu_tables.tsv", "table": "shushu_tables", "kind": "tsv",
        "cols": {"kind": 0, "key": 1, "value": 2, "note": 3},
        "physical_cols": 4,
    },
]

# map/ 下 JS 数据图层（契约 §四 map/ 登记名）：只做落位核对，不做行内 schema 判定。
MAP_JS_AUX = ["powers.js", "powers_poly.js", "cities.js", "rivers.js", "sites.js",
              "events.js", "world_places.js", "world_events.js", "timeline.js",
              "campaigns.js", "china_height.js"]

# 战役 JSON 目录（契约 §一 campaign，§四 map/campaigns/）。
CAMPAIGN_GLOB_DIR = "map/campaigns"

# 二进制词库：无法逐行解析，登记域与落位，行内字段判 SKIP-BINARY。
BINARY_FILES = {
    "zh_ci.bin": ("dict_word", "dict/"),
    "en_dict.bin": ("dict_word", "dict/"),
    "ci_pinyin.bin": ("dict_char", "dict/"),
}

# 契约 §四 books/ 下应分 cn/ en/ 子目录；现状平铺 books/*.txt 记落位不符。
BOOK_DIR = "books/"

# 基础设施 / 视觉资源前缀（不属数据契约面，聚合 SKIP，不逐行判）。
INFRA_PREFIXES = (
    "bg/", "fonts/", "font/", "epub/", "web/", "relation/", "scripts/",
    "textmate/", "licenses/", "defaultData/", "images/", "vue/", "help/",
)
INFRA_EXACT = {
    "18PlusList.txt", "cronet.json", "js_source_template.js", "schema.txt",
    "ui_tokens.txt", "disclaimer.md", "LICENSE.md",
    "privacyPolicy.md", "storageHelp.md", "updateLog.md",
}

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets")


# ---------------------------------------------------------------------------
# 单行 / 单文件校验
# ---------------------------------------------------------------------------

def _blank(v: str) -> bool:
    return v is None or str(v).strip() == ""


def check_tsv(reg: dict) -> dict:
    """校验一个 TSV/词表文件，返回结果字典。"""
    rel = reg["path"]
    table = TABLES[reg["table"]]
    path = os.path.join(ASSETS_DIR, rel)
    res = {"file": rel, "table": reg["table"], "kind": reg["kind"],
           "verdict": "PASS", "codes": [], "rows": 0, "issues": {},
           "source_rows": 0, "confidence_rows": 0, "note": ""}

    if not os.path.exists(path):
        res["verdict"] = "FAIL"
        res["codes"].append("MISSING-FILE")
        return res

    cols = reg.get("cols", {})
    enum_cols = table["enum_cols"]
    issues: dict[str, int] = {}

    def bump(code: str, n: int = 1):
        issues[code] = issues.get(code, 0) + n

    with open(path, encoding="utf-8") as fh:
        raw_lines = fh.readlines()

    data_rows = []
    for line in raw_lines:
        line = line.rstrip("\n").rstrip("\r")
        if not line or line.startswith("#"):
            continue
        data_rows.append(line.split("\t"))

    res["rows"] = len(data_rows)
    if not data_rows:
        bump("EMPTY")
        res["verdict"] = "FAIL"
        res["issues"] = issues
        return res

    # 1) 字段对齐：契约字段是否都有物理列映射；物理列是否超出映射。
    # coord|geometry 为二选一（契约 §一 place_entity），任一映射到即可。
    # field_delegated：契约字段确实存在，但承载在另一张表（人名的 aliases 在 people/person_l1.txt，
    # person.txt 是 CBDB 只读兜底索引，id/source/confidence 由 L1 表提供）。
    # 为什么不算 FAIL：字段没丢、也没编造，只是不在同一物理文件；按 FAIL 判会逼人往兜底表里灌假标签。
    # 为什么仍要 WARN：让人看得见"这张表靠别人补列"，不许悄悄当完整表用。
    delegated = reg.get("field_delegated", {})

    def field_mapped(f: str) -> bool:
        if f in cols:
            return True
        if "|" in f:
            return any(opt in cols for opt in f.split("|"))
        if f in delegated:
            return True
        return False

    missing_fields = [f for f in table["fields"] if not field_mapped(f)]
    if missing_fields:
        bump("FIELD-MISSING:" + "/".join(missing_fields))
    used_delegated = [f for f in table["fields"] if f not in cols and f in delegated]
    if used_delegated:
        bump("FIELD-DELEGATED:" + "/".join(used_delegated))
    physical = reg.get("physical_cols")
    actual_cols = collections_counter_len(data_rows)
    if physical and actual_cols != physical:
        bump("FIELD-COUNT:%d!=%d" % (actual_cols, physical))
    # 复合列（如 coord: "3,4"）要展开成两个物理下标再判额外列；
    # 为什么：不展开时 "3,4" 这个字符串进不了 range(actual_cols)，经纬两列会被误判成 FIELD-EXTRA。
    mapped = set()
    for v in cols.values():
        if isinstance(v, str) and "," in v:
            mapped.update(int(x) for x in v.split(",") if x.strip().isdigit())
        elif isinstance(v, int):
            mapped.add(v)
    extras = [i for i in range(actual_cols) if i not in mapped]
    if extras:
        bump("FIELD-EXTRA:%d列" % len(extras))

    # 2) 逐行判必填 / 枚举 / source / confidence。
    for row in data_rows:
        def val(field: str):
            idx = cols.get(field)
            if idx is None or idx >= len(row):
                return None
            return row[idx]

        resolved = val("sourceResolved")
        fb_row = table.get("fallback_rows") and resolved == "false"
        for req in table["required"]:
            if fb_row and req in ("bookName", "sectionName", "lineNo", "quote"):
                continue
            if req in cols and _blank(val(req)):
                bump("REQUIRED-EMPTY:" + req)
        if fb_row and _blank(val("fallbackReason")):
            bump("REQUIRED-EMPTY:fallbackReason")
        for field, enum_name in enum_cols.items():
            v = val(field)
            if v is not None and not _blank(v) and v not in ENUMS[enum_name]:
                bump("ENUM-%s:%s" % (enum_name, v))
        if table["needs_source"] and "source" in cols:
            if not _blank(val("source")):
                res["source_rows"] += 1
            else:
                bump("NO-SOURCE")
        if table["needs_confidence"] and "confidence" in cols:
            if not _blank(val("confidence")):
                res["confidence_rows"] += 1
            else:
                bump("NO-CONFIDENCE")

    # 历史兜底索引未带标签列：source/confidence 整列缺失记 WARN，不算逐行空值。
    if reg.get("no_source_confidence"):
        bump("NO-SOURCE-COLUMN")
        bump("NO-CONFIDENCE-COLUMN")

    # 辅助/派生表（别名表、同名消歧表、保底词表等）只携带契约子集列：
    # schema 缺口降级为 AUX-* WARN 可见，不进 schema FAIL 闸；落位问题另算。
    if reg.get("aux"):
        issues = {"AUX-" + k: v for k, v in issues.items()}

    res["issues"] = issues
    res["verdict"] = summarize(issues, reg)
    return res


def collections_counter_len(rows: list[list[str]]) -> int:
    """取数据行最常见的物理列数（畸形单列不淹没主流列宽）。"""
    cnt: dict[int, int] = {}
    for r in rows:
        cnt[len(r)] = cnt.get(len(r), 0) + 1
    return max(cnt, key=lambda k: cnt[k]) if cnt else 0


def check_campaign(path: str, rel: str) -> dict:
    res = {"file": rel, "table": "campaign", "kind": "json",
           "verdict": "PASS", "codes": [], "rows": 1, "issues": {},
           "source_rows": 0, "confidence_rows": 0, "note": ""}
    issues: dict[str, int] = {}

    def bump(code: str, n: int = 1):
        issues[code] = issues.get(code, 0) + n

    try:
        with open(path, encoding="utf-8") as fh:
            d = json.load(fh)
    except (OSError, json.JSONDecodeError) as exc:
        bump("PARSE-ERR:" + type(exc).__name__)
        res["issues"] = issues
        res["verdict"] = "FAIL"
        return res

    table = TABLES["campaign"]
    for req in table["required"]:
        if req not in d or d[req] is None:
            bump("FIELD-MISSING:" + req)
    if d.get("source"):
        res["source_rows"] = 1
    else:
        bump("NO-SOURCE")
    if d.get("confidence") in ENUMS["confidence"]:
        res["confidence_rows"] = 1
    elif "confidence" not in d:
        bump("NO-CONFIDENCE")
    else:
        bump("ENUM-confidence:" + str(d["confidence"]))

    for army in d.get("armies", []):
        at = army.get("type")
        if at is not None and at not in ENUMS["army_type"]:
            bump("ENUM-army_type:" + str(at))

    res["issues"] = issues
    res["verdict"] = summarize(issues, {"aux": False})
    return res


def check_route_json(path: str, rel: str) -> dict:
    res = {"file": rel, "table": "route", "kind": "json",
           "verdict": "PASS", "codes": [], "rows": 0, "issues": {},
           "source_rows": 0, "confidence_rows": 0, "note": ""}
    issues: dict[str, int] = {}

    def bump(code: str, n: int = 1):
        issues[code] = issues.get(code, 0) + n

    try:
        with open(path, encoding="utf-8") as fh:
            doc = json.load(fh)
    except (OSError, json.JSONDecodeError) as exc:
        bump("PARSE-ERR:" + type(exc).__name__)
        res["issues"] = issues
        res["verdict"] = "FAIL"
        return res

    routes = doc.get("routes", []) if isinstance(doc, dict) else []
    res["rows"] = len(routes)
    req = TABLES["route"]["required"]
    for r in routes:
        for key in req:
            if key not in r or _blank(r.get(key)):
                bump("REQUIRED-EMPTY:" + key)
        if r.get("source"):
            res["source_rows"] += 1
        else:
            bump("NO-SOURCE")
        if r.get("confidence") in ENUMS["confidence"]:
            res["confidence_rows"] += 1
        else:
            bump("NO-CONFIDENCE")

    res["issues"] = issues
    res["verdict"] = summarize(issues, {"aux": False})
    return res


def check_era_json(path: str, rel: str) -> dict:
    res = {"file": rel, "table": "era", "kind": "json-array",
           "verdict": "PASS", "codes": [], "rows": 0, "issues": {},
           "source_rows": 0, "confidence_rows": 0, "note": ""}
    issues: dict[str, int] = {}

    def bump(code: str, n: int = 1):
        issues[code] = issues.get(code, 0) + n

    try:
        with open(path, encoding="utf-8") as fh:
            doc = json.load(fh)
    except (OSError, json.JSONDecodeError) as exc:
        bump("PARSE-ERR:" + type(exc).__name__)
        res["issues"] = issues
        res["verdict"] = "FAIL"
        return res

    res["rows"] = len(doc)
    # 物理键：n=名, d=国别, a=在位start, b=在位end；契约另需 谥庙号/source/confidence。
    for row in doc:
        for key in ("n", "a", "b", "d"):
            if key not in row or _blank(row.get(key)):
                bump("REQUIRED-EMPTY:" + key)
        if row.get("source"):
            res["source_rows"] += 1
        else:
            bump("NO-SOURCE")
        if row.get("confidence") in ENUMS["confidence"]:
            res["confidence_rows"] += 1
        else:
            bump("NO-CONFIDENCE")

    res["issues"] = issues
    res["verdict"] = summarize(issues, {"aux": False})
    return res


def check_json_aux(path: str, rel: str, table: str) -> dict:
    """JSON 派生辅助层：只判可解析与条目数，不套核心表必填/枚举。"""
    res = {"file": rel, "table": table, "kind": "json-aux",
           "verdict": "PASS", "codes": [], "rows": 0, "issues": {},
           "source_rows": 0, "confidence_rows": 0, "note": "派生辅助层"}
    try:
        with open(path, encoding="utf-8") as fh:
            doc = json.load(fh)
        res["rows"] = len(doc) if isinstance(doc, (list, dict)) else 1
    except (OSError, json.JSONDecodeError) as exc:
        res["issues"]["PARSE-ERR"] = 1
        res["verdict"] = "FAIL"
    return res


def check_csv_aux(path: str, rel: str) -> dict:
    """astro/*.csv：不在冻结 v1 核心表内（备案 §7.2 星宿类），只判列宽一致性。"""
    res = {"file": rel, "table": "astro-aux", "kind": "csv",
           "verdict": "PASS", "codes": [], "rows": 0, "issues": {},
           "source_rows": 0, "confidence_rows": 0, "note": "未在冻结 v1 表契约内"}
    issues: dict[str, int] = {}
    with open(path, encoding="utf-8", newline="") as fh:
        rows = list(csv.reader(fh))
    header = rows[0] if rows else []
    body = [r for r in rows[1:] if r and any(c.strip() for c in r)]
    res["rows"] = len(body)
    width = len(header)
    for r in body:
        if len(r) != width:
            issues["CSV-WIDTH"] = issues.get("CSV-WIDTH", 0) + 1
    if "source" in header:
        res["source_rows"] = sum(1 for r in body if r[header.index("source")].strip())
    res["issues"] = issues
    res["verdict"] = "WARN" if issues else "PASS"
    return res


def summarize(issues: dict[str, int], reg: dict) -> str:
    """把问题字典归并成 PASS / WARN / FAIL。

    注意 ``NO-SOURCE-COLUMN`` / ``NO-CONFIDENCE-COLUMN`` 是整列缺失的历史兜底标记，
    先于 ``NO-SOURCE`` 前缀判定，避免前缀碰撞把 WARN 抬成 FAIL。
    """
    warn_exact = {"NO-SOURCE-COLUMN", "NO-CONFIDENCE-COLUMN"}
    fail_prefixes = ("FIELD-MISSING", "REQUIRED-EMPTY", "ENUM-", "NO-SOURCE",
                     "NO-CONFIDENCE", "PARSE-ERR", "EMPTY", "MISSING-FILE")
    warn_prefixes = ("FIELD-EXTRA", "FIELD-COUNT", "AUX-", "FIELD-DELEGATED")
    for code in issues:
        if code in warn_exact:
            continue
        if any(code.startswith(p) for p in fail_prefixes):
            return "FAIL"
    for code in issues:
        if code in warn_exact or any(code.startswith(p) for p in warn_prefixes):
            return "WARN"
    return "PASS"


# ---------------------------------------------------------------------------
# 落位校验（契约 §四）
# ---------------------------------------------------------------------------

def location_check(rel: str, expect_dir: str | None, legacy_flat: bool) -> tuple[str, str]:
    """返回 (verdict, code)。expect_dir 为 None 表示 §四未规定目录。"""
    if expect_dir is None:
        return "PASS", "LOCATION-UNSPECIFIED"
    norm = rel.replace("\\", "/")
    # books/ 契约要求再分 cn/ en/ 子目录，平铺 books/*.txt 判不符。
    if expect_dir == "books/":
        sub = norm[len("books/"):] if norm.startswith("books/") else norm
        if sub.startswith(("cn/", "en/")):
            return "PASS", "LOCATION-OK"
        return ("WARN" if legacy_flat else "FAIL"), "LOCATION-FLAT"
    if norm.startswith(expect_dir):
        return "PASS", "LOCATION-OK"
    if legacy_flat:
        return "WARN", "LOCATION-FLAT"
    return "FAIL", "LOCATION-MISPLACED"


# ---------------------------------------------------------------------------
# 扫描主流程
# ---------------------------------------------------------------------------

def scan(args: argparse.Namespace) -> list[dict]:
    results: list[dict] = []

    # 注册表内 TSV / JSON 文件
    for reg in FILE_REGISTRY:
        rel = reg["path"]
        path = os.path.join(ASSETS_DIR, rel)
        if reg["kind"] == "tsv" or reg["kind"] == "wordlist":
            res = check_tsv(reg)
        elif reg["kind"] == "json-array":
            res = check_era_json(path, rel)
        elif reg["kind"] == "route-json":
            res = check_route_json(path, rel)
        elif reg["kind"] == "json-aux":
            res = check_json_aux(path, rel, reg["table"])
        else:
            continue

        loc_verdict, loc_code = location_check(rel, reg.get("expect_dir"),
                                               args.legacy_flat)
        res["location"] = loc_code
        if loc_verdict == "FAIL":
            res["verdict"] = "FAIL"
            res["issues"].setdefault("LOCATION-MISPLACED", 1)
        elif loc_verdict == "WARN":
            res["issues"].setdefault("LOCATION-FLAT", 1)
            if res["verdict"] == "PASS":
                res["verdict"] = "WARN"
        results.append(res)

    # 战役 JSON 目录
    camp_dir = os.path.join(ASSETS_DIR, CAMPAIGN_GLOB_DIR)
    if os.path.isdir(camp_dir):
        for root, _, files in os.walk(camp_dir):
            for fn in sorted(files):
                if not fn.endswith(".json"):
                    continue
                full = os.path.join(root, fn)
                rel = os.path.relpath(full, ASSETS_DIR).replace("\\", "/")
                res = check_campaign(full, rel)
                loc_verdict, loc_code = location_check(rel, "map/campaigns/",
                                                       args.legacy_flat)
                res["location"] = loc_code
                if loc_verdict == "FAIL":
                    res["verdict"] = "FAIL"
                results.append(res)

    # map/ JS 数据图层：落位核对，不做行内 schema 判定。
    for fn in MAP_JS_AUX:
        rel = "map/" + fn
        path = os.path.join(ASSETS_DIR, rel)
        if not os.path.exists(path):
            continue
        loc_verdict, loc_code = location_check(rel, "map/", args.legacy_flat)
        results.append({"file": rel, "table": "map-layer", "kind": "js-aux",
                        "verdict": loc_verdict, "codes": [loc_code], "rows": -1,
                        "issues": {} if loc_code == "LOCATION-OK" else {loc_code: 1},
                        "source_rows": -1, "confidence_rows": -1,
                        "location": loc_code, "note": "JS 图层，契约 §四 map/ 登记名"})

    # 二进制词库
    for fn, (table, expect) in BINARY_FILES.items():
        path = os.path.join(ASSETS_DIR, fn)
        res = {"file": fn, "table": table, "kind": "bin", "verdict": "SKIP",
               "codes": ["BINARY-SKIP"], "rows": -1, "issues": {},
               "source_rows": -1, "confidence_rows": -1,
               "note": "二进制紧凑格式，行内字段不可逐行解析"}
        loc_verdict, loc_code = location_check(fn, expect, args.legacy_flat)
        res["location"] = loc_code
        if loc_verdict == "WARN":
            res["issues"]["LOCATION-FLAT"] = 1
        results.append(res)

    # astro CSV 辅助表
    astro_dir = os.path.join(ASSETS_DIR, "astro")
    if os.path.isdir(astro_dir):
        for fn in sorted(os.listdir(astro_dir)):
            if fn.endswith(".csv"):
                rel = "astro/" + fn
                results.append(check_csv_aux(os.path.join(astro_dir, fn), rel))

    # books/*.txt 现状平铺（契约 §4 books/cn|en）
    books_dir = os.path.join(ASSETS_DIR, BOOK_DIR)
    if os.path.isdir(books_dir):
        for fn in sorted(os.listdir(books_dir)):
            full = os.path.join(books_dir, fn)
            if not os.path.isfile(full):
                continue
            rel = BOOK_DIR + fn
            loc_verdict, loc_code = location_check(rel, "books/", args.legacy_flat)
            res = {"file": rel, "table": "book-text", "kind": "txt",
                   "verdict": loc_verdict if loc_verdict != "PASS" else "PASS",
                   "codes": [loc_code], "rows": -1, "issues": {},
                   "source_rows": -1, "confidence_rows": -1,
                   "note": "古籍原文，契约 §4 要求 cn/ en/ 分目录"}
            if loc_verdict == "WARN":
                res["issues"]["LOCATION-FLAT"] = 1
            results.append(res)

    # 契约表无落盘文件：占位 WARN，缺口可见（灌数顺序见报告第三节）。
    present = {r["table"] for r in results}
    for tname in TABLES:
        if tname not in present:
            results.append({"file": "<无落盘文件>", "table": tname,
                            "kind": "missing", "verdict": "WARN",
                            "codes": ["MISSING-TABLE"], "rows": 0,
                            "issues": {"MISSING-TABLE": 1},
                            "source_rows": 0, "confidence_rows": 0,
                            "location": "LOCATION-UNSPECIFIED",
                            "note": "契约表尚无数据文件"})

    # 表过滤
    if args.table:
        results = [r for r in results if r["table"] == args.table]
    return results


def summarize_results(results: list[dict]) -> dict:
    tables = sorted({r["table"] for r in results})
    files = len(results)
    violations = 0
    misplaced = 0
    fails = warns = passes = skips = 0
    for r in results:
        if r["verdict"] == "FAIL":
            fails += 1
            violations += sum(r["issues"].values())
        elif r["verdict"] == "WARN":
            warns += 1
        elif r["verdict"] == "SKIP":
            skips += 1
        else:
            passes += 1
        if r.get("location") in ("LOCATION-FLAT", "LOCATION-MISPLACED"):
            misplaced += 1
    return {"tables": len(tables), "table_names": tables, "files": files,
            "violations": violations, "misplaced": misplaced,
            "pass": passes, "warn": warns, "fail": fails, "skip": skips}


def gate_line(summary: dict) -> str:
    if summary["fail"] > 0:
        verdict = "FAIL"
    else:
        verdict = "PASS"
    return ("DATA-CONTRACT: %s（%d 表 / %d 文件 / 违规 %d）"
            % (verdict, summary["tables"], summary["files"], summary["violations"]))


# ---------------------------------------------------------------------------
# --verify-spec：内置常量与磁盘 md 逐表对照
# ---------------------------------------------------------------------------

# md 中文小节名 → 内置表键（契约 §二 字库/词库各节为中文标题）。
_ZH_HEADING = {"字典": "dict_char", "词库": "dict_word",
               "异体字": "variant", "字源": "glyph"}


def _base_field(name: str) -> str:
    """去掉枚举括号 / 集合后缀 / 或选择后缀，取字段基名。

    例：``type(点|面)`` → ``type``；``coord 或 geometry`` → ``coord``。
    """
    base = re.split(r"[({\[]", name.strip())[0].strip()
    base = re.split(r"[|]|或", base)[0].strip()
    return base


def verify_spec(md_path: str) -> list[str]:
    """解析 md 的 ``### 表名`` + 反引号字段行，与内置 TABLES 比对，返回漂移说明列表。"""
    drifts: list[str] = []
    if not os.path.exists(md_path):
        return ["SPEC-MISSING: %s 不存在，无法对照内置常量" % md_path]

    text = open(md_path, encoding="utf-8").read()
    md_tables: dict[str, list[str]] = {}
    headings = re.split(r"\n###\s+", text)
    for block in headings[1:]:
        title = block.splitlines()[0].strip()
        m = re.match(r"([A-Za-z_]+)", title)
        tname = m.group(1) if m else next(
            (v for zh, v in _ZH_HEADING.items() if zh in title), None)
        if not tname:
            continue
        code_m = re.search(r"`([^`]+)`", block, re.S)
        if not code_m:
            continue
        raw = re.sub(r"\s+", " ", code_m.group(1))
        fields = [_base_field(f) for f in raw.split(",") if f.strip()]
        md_tables[tname] = fields

    for tname, spec in TABLES.items():
        md_fields = md_tables.get(tname)
        if md_fields is None:
            drifts.append("SPEC-DRIFT: 内置表 %s 在 md 中未找到对应小节" % tname)
            continue
        builtin = {_base_field(f) for f in spec["fields"]}
        # source/confidence 为卷首全局标签，campaign 等嵌套表小节行未逐字列出，不参与比对。
        md_set = set(md_fields)
        if not builtin <= md_set | {"source", "confidence"}:
            drifts.append("SPEC-DRIFT: %s 内置字段未在 md 出现 内置=%s md=%s"
                          % (tname, sorted(builtin), md_fields))
    return drifts


# ---------------------------------------------------------------------------

def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="落文数据契约合规闸（只读）")
    ap.add_argument("--json", action="store_true", help="输出机器可读 JSON")
    ap.add_argument("--table", help="只判指定表（如 person / campaign / route）")
    ap.add_argument("--legacy-flat", action="store_true",
                    help="平铺根目录落位判 WARN 而非 FAIL；落位不符文件数仍统计")
    ap.add_argument("--verify-spec", metavar="MD_PATH",
                    help="与磁盘契约 md 逐表对照内置常量，漂移即报错")
    args = ap.parse_args()

    if args.verify_spec:
        drifts = verify_spec(args.verify_spec)
        if drifts:
            for d in drifts:
                print(d)
            print("SPEC-VERIFY: FAIL（%d 处漂移）" % len(drifts))
            return 1
        print("SPEC-VERIFY: PASS（内置常量与 md 一致）")

    if not os.path.isdir(ASSETS_DIR):
        print("ASSETS-DIR-MISSING: %s" % ASSETS_DIR)
        return 1

    results = scan(args)
    summary = summarize_results(results)
    line = gate_line(summary)

    if args.json:
        out = {"summary": summary, "gateLine": line, "files": results}
        print(json.dumps(out, ensure_ascii=False, indent=2))
    else:
        print("== 数据契约合规闸 ==")
        print("契约: %s %s（内置常量；--verify-spec 对照磁盘 md）"
              % (CONTRACT_MD_NAME, CONTRACT_VERSION))
        print("扫描根: app/src/main/assets/  模式: %s"
              % ("legacy-flat(落位=WARN)" if args.legacy_flat else "strict(落位=FAIL)"))
        # 取值自证（W322）：判据对象取自内置注册表（表名/物理列映射）+ 扫描根实况，
        # 打印命中表数/文件数；不打印取值对象，读错来源在屏幕上看不见。
        print("SRC  取值对象：内置文件注册表 FILE_REGISTRY（%d 条登记，含表名/物理列映射）"
              "；扫描根 app/src/main/assets/ 递归命中 %d 表 / %d 文件"
              % (len(FILE_REGISTRY), summary["tables"], summary["files"]))
        print()
        for r in results:
            issue_txt = ", ".join("%s×%d" % (k, v) for k, v in r["issues"].items())
            if not issue_txt:
                issue_txt = "—"
            print("[%s] %s — %s: %s | %s"
                  % (r["verdict"], r["file"], r["table"],
                     ("行 %s" % r["rows"]) if r["rows"] >= 0 else "二进制/原文",
                     issue_txt))
        print()
        print("汇总: %d 表 / %d 文件 | PASS %d WARN %d FAIL %d SKIP %d | "
              "落位不符 %d | 违规 %d"
              % (summary["tables"], summary["files"], summary["pass"],
                 summary["warn"], summary["fail"], summary["skip"],
                 summary["misplaced"], summary["violations"]))
        print(line)

    return 1 if summary["fail"] > 0 else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
