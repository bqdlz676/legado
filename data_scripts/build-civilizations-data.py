#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""世界文明年表专题域数据构建与校验（topics/civilizations）。

为什么单进程离线生成：容器 2 核 3G，本脚本纯标准库、不联网、不并行；
产物由脚本内种子公版年表直接落盘，重跑两次字节级一致（幂等，见 manifest sha256）。

产物（app/src/main/assets/topics/civilizations/）：
  dynasties.json          按文明分区的王朝/朝代序列（十二 civ）
  events.json             里程碑事件（建国/灭亡/战役/法典/技术/宗教/迁徙）
  parallel.json           横切年份：同一时刻并行的文明与代表政权
  civ_unresolved.tsv      起始年不可考 / 分期有争议的挂账条目
  topic_civilizations_manifest.json  rows/bytes/sha256 清单

口径：公元前年份用负数；取不到确切起始年写 null 并登记 unresolved；
有争议的在 note 写两说并降 confidence。坐标 WGS-84 概位，公版地理常识。

用法（仓库根）：
  python3 data_scripts/build-civilizations-data.py          # 生成并自检
  python3 data_scripts/build-civilizations-data.py --check   # 只比对清单，不写盘
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import os
import sys

# ---------------------------------------------------------------------------
# 路径与常量
# ---------------------------------------------------------------------------

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TOPIC_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "topics", "civilizations")

DYNASTIES_FILE = "dynasties.json"
EVENTS_FILE = "events.json"
PARALLEL_FILE = "parallel.json"
UNRESOLVED_FILE = "civ_unresolved.tsv"
MANIFEST_FILE = "topic_civilizations_manifest.json"

LAST_UPDATED = "2026-12-02"  # 固定口径日，保证幂等；不用 date.today()

CIVS = [
    "mesopotamia", "egypt", "anatolia", "greece", "rome", "persia",
    "central_asia", "india", "east_asia", "se_asia", "america", "africa",
]
CIV_LABEL = {
    "mesopotamia": "两河",
    "egypt": "埃及",
    "anatolia": "安纳托利亚",
    "greece": "希腊",
    "rome": "罗马-意大利",
    "persia": "波斯",
    "central_asia": "中亚",
    "india": "印度",
    "east_asia": "东亚",
    "se_asia": "东南亚",
    "america": "美洲",
    "africa": "非洲",
}

# 并立政权登记表：同一地理文明内与邻邦同期并存、非继承关系的王朝。
# 为什么单列：规格要求同文明年代不重叠；真实历史中跨区域政权长期并立，
# 在此显式登记并在 note 注明，避免校验把并立误判成继承链断裂。
CONTEMPORARY = {
    "mesopotamia-uruk": "与埃利都同为两河早期城邦，并存非继承",
    "mesopotamia-isin-larsa": "与古巴比伦前期并立两河南部",
    "mesopotamia-kassite": "与中亚述、米坦尼同期并立",
    "mesopotamia-mitanni": "与中亚述南北并立",
    "mesopotamia-neo-babylon": "与新亚述晚期并立争霸",
    "anatolia-phrygia": "与新赫梯诸邦同期",
    "anatolia-galatia": "与本都东西并立",
    "anatolia-cilicia": "与罗姆苏丹国沿海并立",
    "anatolia-trebizond": "与罗姆、奥斯曼黑海沿岸并立",
    "rome-venice": "海上共和国，与教宗国等本土政权并立",
    "rome-two-sicilies": "南意王国，与教宗国并立",
    "persia-elam": "与米底先后并存伊朗高原",
    "persia-saffarid": "与塔希尔、萨曼同期东部并立",
    "persia-buyid": "与萨曼、加兹尼西部并立",
    "persia-ghaznavid": "与白益、塞尔柱同期并立",
    "persia-safavid": "与帖木儿残余后期并立过渡",
    "central_asia-sogdian": "与月氏东西并存",
    "central_asia-hephthalite": "与突厥汗国草原并立",
    "central_asia-karakhanid": "与花剌子模东西并立",
    "central_asia-khwarazm": "与喀喇汗、察合台先后并立",
    "central_asia-chagatai": "与布哈拉、希瓦诸汗国并立",
    "central_asia-shaybanid": "与希瓦汗国并立河中",
    "central_asia-khiva": "与布哈拉、浩罕并立",
    "central_asia-dzungar": "与浩罕西域并立",
    "india-vedic": "与俱卢部族联盟并存",
    "india-kuru": "与摩揭陀城邦并立恒河上游",
    "india-rashtrakuta": "与波罗王朝南北并立",
    "india-chola": "与拉什特拉库塔、德里苏丹国并立南印",
    "india-vijayanagara": "与德里苏丹国并立南印",
    "india-maratha": "与莫卧儿晚期并立西印",
    "east_asia-yamato": "日本列岛政权，与中国六朝并立",
    "east_asia-heian": "日本政权，与唐朝后期并立",
    "east_asia-five-dynasties": "与日本平安、高丽同期并立",
    "east_asia-goryeo": "朝鲜半岛政权，与宋朝并立",
    "east_asia-kamakura": "日本幕府，与元朝并立",
    "east_asia-joseon": "朝鲜王朝，与明朝并立",
    "east_asia-edo": "日本幕府，与清朝并立",
    "se_asia-champa": "沿海诸邦，与扶南、真腊并立",
    "se_asia-chenla": "与占婆、室利佛逝同期",
    "se_asia-srivijaya": "海上王国，与真腊、吴哥并立",
    "se_asia-pagan": "缅甸政权，与吴哥并立",
    "se_asia-dai-viet": "越南政权，与素可泰并立",
    "se_asia-sukhothai": "泰人王国，与满者伯夷、大越同期",
    "se_asia-majapahit": "爪哇岛国联盟，与阿瑜陀耶并立",
    "se_asia-lan-xang": "老挝王国，与阿瑜陀耶并立",
}

EVENT_KINDS = {"polity", "war", "law", "tech", "religion", "migration"}
CONFIDENCE = {"high", "medium", "low"}

# 公版地理常识参考坐标（lon, lat）；自检时王朝首都坐标须落在 100 km 内。
# 为何单列参考表：王朝行内坐标与参考表对拍，防止录入时经纬度串位。
REF_COORDS = {
    # 两河
    "埃利都": (45.980, 30.820),
    "乌鲁克": (45.647, 31.033),
    "基什": (44.650, 32.540),
    "乌尔": (46.103, 30.964),
    "拉尔萨": (45.850, 31.200),
    "巴比伦": (44.424, 32.542),
    "阿淑尔": (43.260, 35.440),
    "尼尼微": (43.150, 36.360),
    "塞琉西亚": (44.400, 33.100),
    "泰西封": (44.580, 33.090),
    "巴格达": (44.361, 33.315),
    # 埃及
    "希拉孔波利斯": (32.770, 25.090),
    "孟菲斯": (31.250, 29.867),
    "底比斯": (32.642, 25.700),
    "阿瓦里斯": (31.821, 30.787),
    "塔尼斯": (31.900, 30.967),
    "塞易斯": (30.770, 30.960),
    "亚历山大": (29.916, 31.202),
    "福斯塔特": (31.240, 30.000),
    "开罗": (31.250, 30.063),
    # 安纳托利亚
    "哈图沙": (34.630, 40.020),
    "卡尔基米什": (38.020, 36.880),
    "戈尔迪翁": (30.620, 39.650),
    "萨迪斯": (28.030, 38.480),
    "安卡拉": (32.860, 39.930),
    "阿马西亚": (35.830, 40.650),
    "君士坦丁堡": (28.980, 41.014),
    "科尼亚": (32.490, 37.870),
    "西斯": (35.580, 37.270),
    "特拉布宗": (39.813, 40.869),
    # 希腊
    "克诺索斯": (25.163, 35.298),
    "迈锡尼": (22.756, 37.731),
    "雅典": (23.728, 37.984),
    "佩拉": (22.517, 40.758),
    "科林斯": (22.951, 37.940),
    "那不勒斯": (14.268, 40.852),
    # 罗马-意大利
    "罗马": (12.670, 41.969),
    "米兰": (9.190, 45.464),
    "拉文纳": (12.200, 44.417),
    "帕维亚": (9.160, 45.180),
    "威尼斯": (12.330, 45.440),
    "佛罗伦萨": (11.255, 43.770),
    # 波斯
    "苏萨": (48.250, 32.190),
    "埃克巴坦那": (48.310, 34.800),
    "波斯波利斯": (52.890, 29.930),
    "雷伊": (51.440, 35.600),
    "梅尔夫": (62.190, 37.660),
    "扎兰季": (61.870, 31.030),
    "布哈拉": (64.429, 39.770),
    "加兹尼": (68.330, 33.550),
    "伊斯法罕": (51.670, 32.650),
    "大不里士": (46.290, 38.080),
    "撒马尔罕": (66.960, 39.650),
    "德黑兰": (51.420, 35.690),
    # 中亚
    "片治肯特": (68.310, 39.480),
    "巴尔赫": (67.100, 36.750),
    "白沙瓦": (71.580, 34.020),
    "哈拉和林": (102.837, 47.192),
    "巴拉沙衮": (75.300, 42.750),
    "玉龙杰赤": (61.830, 41.500),
    "阿力麻里": (80.310, 44.000),
    "希瓦": (60.360, 41.380),
    "浩罕": (70.930, 40.530),
    "伊犁": (81.320, 43.910),
    # 印度
    "摩亨佐-达罗": (68.140, 27.330),
    "王舍城": (85.420, 25.030),
    "华氏城": (85.140, 25.600),
    "阿玛拉瓦蒂": (80.360, 16.580),
    "曲女城": (79.980, 26.890),
    "毗诃罗普尔": (90.420, 23.990),
    "埃洛拉": (75.000, 20.020),
    "坦贾武尔": (79.140, 10.790),
    "亨比": (76.470, 15.330),
    "德里": (77.210, 28.610),
    "阿格拉": (78.010, 27.180),
    "浦那": (73.860, 18.520),
    # 东亚
    "二里头": (112.700, 34.620),
    "安阳": (114.390, 36.100),
    "镐京": (108.940, 34.340),
    "洛邑": (112.450, 34.620),
    "咸阳": (108.710, 34.360),
    "长安": (108.940, 34.340),
    "洛阳": (112.450, 34.620),
    "建康": (118.780, 32.060),
    "开封": (114.350, 34.800),
    "大都": (116.400, 39.900),
    "北京": (116.400, 39.900),
    "大阪": (135.500, 34.690),
    "京都": (135.768, 35.012),
    "镰仓": (139.550, 35.320),
    "东京": (139.692, 35.689),
    "开城": (126.550, 37.970),
    "首尔": (126.980, 37.570),
    # 东南亚
    "波罗勉": (115.300, 11.800),
    "伊奢那城": (105.000, 12.500),
    "吴哥": (103.870, 13.410),
    "美山": (108.100, 15.700),
    "河内": (105.850, 21.030),
    "琅勃拉邦": (102.136, 19.890),
    "素可泰": (99.700, 17.020),
    "阿瑜陀耶": (100.570, 14.350),
    "蒲甘": (94.860, 21.170),
    "勃固": (96.480, 17.320),
    "曼德勒": (96.080, 21.980),
    "巨港": (104.750, -2.990),
    "特鲁武兰": (112.420, -7.530),
    # 美洲
    "卡拉尔": (-77.520, -10.890),
    "查文": (-77.190, -9.590),
    "莫切": (-80.030, -8.170),
    "纳斯卡": (-75.010, -14.840),
    "蒂瓦纳库": (-68.670, -16.550),
    "瓦里": (-73.630, -13.620),
    "蒙特阿尔班": (-96.770, 17.050),
    "特奥蒂瓦坎": (-98.840, 19.690),
    "蒂卡尔": (-89.630, 17.220),
    "图拉": (-99.340, 20.050),
    "特诺奇蒂特兰": (-99.130, 19.430),
    "库斯科": (-71.970, -13.530),
    "卡霍基亚": (-90.060, 38.570),
    "拉文塔": (-93.620, 18.180),
    # 非洲
    "凯尔迈": (30.720, 19.620),
    "麦罗埃": (33.730, 16.940),
    "阿克苏姆": (38.720, 14.130),
    "昆比-萨利赫": (-9.180, 15.770),
    "尼亚尼": (-10.500, 11.300),
    "加奥": (0.040, 16.270),
    "恩加扎尔加穆": (13.390, 13.950),
    "伊费": (4.560, 7.490),
    "贝宁城": (5.620, 6.340),
    "大津巴布韦": (30.930, -20.270),
    "基尔瓦": (39.760, -8.950),
    "马拉喀什": (-7.990, 31.630),
    "贡德尔": (37.470, 12.600),
}

SRC_COMMON = "公版世界通史年表（常识口径）"
SRC_ARCH = "考古断代公版口径"
SRC_TRAD = "传统纪年公版"

# ---------------------------------------------------------------------------
# 王朝种子：start/end 公元前为负；null 表示起始年不可考（登记 unresolved）。
# 字段：id, civ, zh, orig, start, end, capital, lon, lat, source, confidence, note
# ---------------------------------------------------------------------------

DYNASTIES = [
    # ── 两河 mesopotamia ──────────────────────────────────────────────
    {"id": "mesopotamia-eridu", "civ": "mesopotamia", "zh": "埃利都城邦", "orig": "Eridu",
     "start": -5000, "end": -2900, "capital": "埃利都", "lon": 45.980, "lat": 30.820,
     "source": SRC_ARCH, "confidence": "medium", "note": "欧贝德至乌鲁克早期城市，纪年为考古分期概数"},
    {"id": "mesopotamia-uruk", "civ": "mesopotamia", "zh": "乌鲁克时期", "orig": "Uruk Period",
     "start": -3500, "end": -2900, "capital": "乌鲁克", "lon": 45.647, "lat": 31.033,
     "source": SRC_ARCH, "confidence": "medium", "note": "与埃利都晚期在考古层位上叠压，本表按文化分期切分"},
    {"id": "mesopotamia-early-dynastic", "civ": "mesopotamia", "zh": "苏美尔早王朝", "orig": "Early Dynastic",
     "start": -2900, "end": -2334, "capital": "基什", "lon": 44.650, "lat": 32.540,
     "source": SRC_ARCH, "confidence": "medium", "note": "诸城邦并立，基什为传统盟主名号所系"},
    {"id": "mesopotamia-akkad", "civ": "mesopotamia", "zh": "阿卡德帝国", "orig": "Akkadian Empire",
     "start": -2334, "end": -2154, "capital": "阿卡德", "lon": None, "lat": None,
     "source": SRC_COMMON, "confidence": "low", "note": "都城遗址位置学界未定，坐标留空；王表纪年依中年代学"},
    {"id": "mesopotamia-ur-iii", "civ": "mesopotamia", "zh": "乌尔第三王朝", "orig": "Ur III",
     "start": -2112, "end": -2004, "capital": "乌尔", "lon": 46.103, "lat": 30.964,
     "source": SRC_COMMON, "confidence": "high", "note": ""},
    {"id": "mesopotamia-isin-larsa", "civ": "mesopotamia", "zh": "伊辛-拉尔萨时期", "orig": "Isin-Larsa",
     "start": -2004, "end": -1763, "capital": "拉尔萨", "lon": 45.850, "lat": 31.200,
     "source": SRC_COMMON, "confidence": "medium", "note": "伊辛、拉尔萨两邦并立，本表取后期拉尔萨一系"},
    {"id": "mesopotamia-old-babylon", "civ": "mesopotamia", "zh": "古巴比伦王国", "orig": "Old Babylonian",
     "start": -1894, "end": -1595, "capital": "巴比伦", "lon": 44.424, "lat": 32.542,
     "source": SRC_COMMON, "confidence": "high", "note": ""},
    {"id": "mesopotamia-mitanni", "civ": "mesopotamia", "zh": "米坦尼王国", "orig": "Mitanni",
     "start": -1500, "end": -1300, "capital": "瓦舒卡尼", "lon": None, "lat": None,
     "source": SRC_COMMON, "confidence": "low", "note": "都城故址未定，坐标留空；年代为学界区间概数"},
    {"id": "mesopotamia-middle-assyria", "civ": "mesopotamia", "zh": "中亚述王国", "orig": "Middle Assyrian",
     "start": -1400, "end": -1056, "capital": "阿淑尔", "lon": 43.260, "lat": 35.440,
     "source": SRC_COMMON, "confidence": "medium", "note": ""},
    {"id": "mesopotamia-kassite", "civ": "mesopotamia", "zh": "加喜特巴比伦", "orig": "Kassite Dynasty",
     "start": -1595, "end": -1155, "capital": "巴比伦", "lon": 44.424, "lat": 32.542,
     "source": SRC_COMMON, "confidence": "medium", "note": "与中亚述在北部长期并立，非继承关系"},
    {"id": "mesopotamia-neo-assyria", "civ": "mesopotamia", "zh": "新亚述帝国", "orig": "Neo-Assyrian",
     "start": -911, "end": -609, "capital": "尼尼微", "lon": 43.150, "lat": 36.360,
     "source": SRC_COMMON, "confidence": "high", "note": ""},
    {"id": "mesopotamia-neo-babylon", "civ": "mesopotamia", "zh": "新巴比伦王国", "orig": "Neo-Babylonian",
     "start": -626, "end": -539, "capital": "巴比伦", "lon": 44.424, "lat": 32.542,
     "source": SRC_COMMON, "confidence": "high", "note": ""},
    {"id": "mesopotamia-seleucid", "civ": "mesopotamia", "zh": "塞琉古统治两河", "orig": "Seleucid Mesopotamia",
     "start": -312, "end": -141, "capital": "塞琉西亚", "lon": 44.400, "lat": 33.100,
     "source": SRC_COMMON, "confidence": "medium", "note": "空档 -539 至 -312：阿契美尼德波斯统治期"},
    {"id": "mesopotamia-parthian", "civ": "mesopotamia", "zh": "帕提亚两河行省", "orig": "Parthian Mesopotamia",
     "start": -141, "end": 224, "capital": "泰西封", "lon": 44.580, "lat": 33.090,
     "source": SRC_COMMON, "confidence": "medium", "note": ""},
    {"id": "mesopotamia-sasanian", "civ": "mesopotamia", "zh": "萨珊两河行省", "orig": "Sasanian Mesopotamia",
     "start": 224, "end": 651, "capital": "泰西封", "lon": 44.580, "lat": 33.090,
     "source": SRC_COMMON, "confidence": "medium", "note": ""},
    {"id": "mesopotamia-abbasid", "civ": "mesopotamia", "zh": "阿拔斯王朝", "orig": "Abbasid Caliphate",
     "start": 750, "end": 1258, "capital": "巴格达", "lon": 44.361, "lat": 33.315,
     "source": SRC_COMMON, "confidence": "high", "note": "空档 651 至 750：正统哈里发与倭马亚统治期"},

    # ── 埃及 egypt ─────────────────────────────────────────────────────
    {"id": "egypt-naqada", "civ": "egypt", "zh": "涅伽达文化", "orig": "Naqada Culture",
     "start": -4000, "end": -3100, "capital": "希拉孔波利斯", "lon": 32.770, "lat": 25.090,
     "source": SRC_ARCH, "confidence": "medium", "note": "王权萌芽期，城址为聚落中心概位"},
    {"id": "egypt-early-dynastic", "civ": "egypt", "zh": "早王朝时期", "orig": "Early Dynastic",
     "start": -3100, "end": -2686, "capital": "孟菲斯", "lon": 31.250, "lat": 29.867,
     "source": SRC_COMMON, "confidence": "medium", "note": "统一传统纪年以美尼斯/那尔迈为界"},
    {"id": "egypt-old-kingdom", "civ": "egypt", "zh": "古王国", "orig": "Old Kingdom",
     "start": -2686, "end": -2181, "capital": "孟菲斯", "lon": 31.250, "lat": 29.867,
     "source": SRC_COMMON, "confidence": "high", "note": "金字塔时代；年代表依学界通行年表"},
    {"id": "egypt-first-intermediate", "civ": "egypt", "zh": "第一中间期", "orig": "First Intermediate",
     "start": -2181, "end": -2055, "capital": "底比斯", "lon": 32.642, "lat": 25.700,
     "source": SRC_COMMON, "confidence": "medium", "note": "地方割据，底比斯为南方重镇"},
    {"id": "egypt-middle-kingdom", "civ": "egypt", "zh": "中王国", "orig": "Middle Kingdom",
     "start": -2055, "end": -1650, "capital": "底比斯", "lon": 32.642, "lat": 25.700,
     "source": SRC_COMMON, "confidence": "high", "note": ""},
    {"id": "egypt-second-intermediate", "civ": "egypt", "zh": "第二中间期", "orig": "Second Intermediate",
     "start": -1650, "end": -1550, "capital": "阿瓦里斯", "lon": 31.821, "lat": 30.787,
     "source": SRC_COMMON, "confidence": "medium", "note": "喜克索斯人据Delta东北部"},
    {"id": "egypt-new-kingdom", "civ": "egypt", "zh": "新王国", "orig": "New Kingdom",
     "start": -1550, "end": -1070, "capital": "底比斯", "lon": 32.642, "lat": 25.700,
     "source": SRC_COMMON, "confidence": "high", "note": "帝国时代，图特摩斯至拉美西斯诸王"},
    {"id": "egypt-third-intermediate", "civ": "egypt", "zh": "第三中间期", "orig": "Third Intermediate",
     "start": -1070, "end": -664, "capital": "塔尼斯", "lon": 31.900, "lat": 30.967,
     "source": SRC_COMMON, "confidence": "medium", "note": "利比亚王族与努比亚王朝南北分治"},
    {"id": "egypt-late-period", "civ": "egypt", "zh": "晚后期", "orig": "Late Period",
     "start": -664, "end": -332, "capital": "塞易斯", "lon": 30.770, "lat": 30.960,
     "source": SRC_COMMON, "confidence": "medium", "note": "含舍易斯王朝与波斯两次占领期"},
    {"id": "egypt-ptolemaic", "civ": "egypt", "zh": "托勒密王朝", "orig": "Ptolemaic Dynasty",
     "start": -305, "end": -30, "capital": "亚历山大", "lon": 29.916, "lat": 31.202,
     "source": SRC_COMMON, "confidence": "high", "note": "空档 -332 至 -305：马其顿亚历山大及其后继初治期"},
    {"id": "egypt-roman", "civ": "egypt", "zh": "罗马统治埃及", "orig": "Roman Egypt",
     "start": -30, "end": 641, "capital": "亚历山大", "lon": 29.916, "lat": 31.202,
     "source": SRC_COMMON, "confidence": "high", "note": "公元前30年克娄巴特拉七世死，埃及行省化"},
    {"id": "egypt-rashidun", "civ": "egypt", "zh": "正统哈里发埃及", "orig": "Rashidun Egypt",
     "start": 641, "end": 661, "capital": "福斯塔特", "lon": 31.240, "lat": 30.000,
     "source": SRC_COMMON, "confidence": "medium", "note": ""},
    {"id": "egypt-umayyad", "civ": "egypt", "zh": "倭马亚埃及", "orig": "Umayyad Egypt",
     "start": 661, "end": 750, "capital": "福斯塔特", "lon": 31.240, "lat": 30.000,
     "source": SRC_COMMON, "confidence": "medium", "note": ""},
    {"id": "egypt-fatimid", "civ": "egypt", "zh": "法蒂玛王朝", "orig": "Fatimid Caliphate",
     "start": 909, "end": 1171, "capital": "开罗", "lon": 31.250, "lat": 30.063,
     "source": SRC_COMMON, "confidence": "high", "note": "空档 750 至 909：阿拔斯辖下图伦、伊赫什德诸朝"},
    {"id": "egypt-mamluk", "civ": "egypt", "zh": "马穆鲁克王朝", "orig": "Mamluk Sultanate",
     "start": 1250, "end": 1517, "capital": "开罗", "lon": 31.250, "lat": 30.063,
     "source": SRC_COMMON, "confidence": "high", "note": "空档 1171 至 1250：阿尤布王朝"},
    {"id": "egypt-ottoman", "civ": "egypt", "zh": "奥斯曼埃及", "orig": "Ottoman Egypt",
     "start": 1517, "end": 1805, "capital": "开罗", "lon": 31.250, "lat": 30.063,
     "source": SRC_COMMON, "confidence": "medium", "note": "1805 年穆罕默德·阿里自立为帕夏"},
]

DYNASTIES += [
    # ── 安纳托利亚 anatolia ────────────────────────────────────────────
    {"id": "anatolia-hittite-old", "civ": "anatolia", "zh": "赫梯古王国", "orig": "Old Hittite Kingdom",
     "start": -1650, "end": -1500, "capital": "哈图沙", "lon": 34.630, "lat": 40.020,
     "source": SRC_COMMON, "confidence": "medium", "note": ""},
    {"id": "anatolia-hittite-new", "civ": "anatolia", "zh": "赫梯新王国", "orig": "New Hittite Empire",
     "start": -1500, "end": -1178, "capital": "哈图沙", "lon": 34.630, "lat": 40.020,
     "source": SRC_COMMON, "confidence": "high", "note": "与埃及争霸叙利亚-巴勒斯坦"},
    {"id": "anatolia-neo-hittite", "civ": "anatolia", "zh": "新赫梯诸邦", "orig": "Neo-Hittite States",
     "start": -1178, "end": -700, "capital": "卡尔基米什", "lon": 38.020, "lat": 36.880,
     "source": SRC_COMMON, "confidence": "medium", "note": "赫梯崩解后叙利亚北部-陶罗斯诸延续邦"},
    {"id": "anatolia-phrygia", "civ": "anatolia", "zh": "弗里吉亚王国", "orig": "Phrygia",
     "start": -800, "end": -690, "capital": "戈尔迪翁", "lon": 30.620, "lat": 39.650,
     "source": SRC_COMMON, "confidence": "medium", "note": "末期遭辛梅里安人入侵而衰"},
    {"id": "anatolia-lydia", "civ": "anatolia", "zh": "吕底亚王国", "orig": "Lydia",
     "start": -680, "end": -546, "capital": "萨迪斯", "lon": 28.030, "lat": 38.480,
     "source": SRC_COMMON, "confidence": "high", "note": "传说铸金币之国；末王克罗伊斯"},
    {"id": "anatolia-galatia", "civ": "anatolia", "zh": "加拉太王国", "orig": "Galatia",
     "start": -277, "end": -25, "capital": "安卡拉", "lon": 32.860, "lat": 39.930,
     "source": SRC_COMMON, "confidence": "medium", "note": "高卢人东迁所建，后为罗马附庸"},
    {"id": "anatolia-pontus", "civ": "anatolia", "zh": "本都王国", "orig": "Pontus",
     "start": -281, "end": -62, "capital": "阿马西亚", "lon": 35.830, "lat": 40.650,
     "source": SRC_COMMON, "confidence": "medium", "note": "与加拉太同期并立，本都偏北海岸"},
    {"id": "anatolia-byzantine", "civ": "anatolia", "zh": "拜占庭安纳托利亚", "orig": "Byzantine Anatolia",
     "start": 330, "end": 1071, "capital": "君士坦丁堡", "lon": 28.980, "lat": 41.014,
     "source": SRC_COMMON, "confidence": "high", "note": "1071 曼齐刻尔特战后突厥渐入小亚"},
    {"id": "anatolia-seljuk-rum", "civ": "anatolia", "zh": "罗姆苏丹国", "orig": "Sultanate of Rum",
     "start": 1077, "end": 1308, "capital": "科尼亚", "lon": 32.490, "lat": 37.870,
     "source": SRC_COMMON, "confidence": "high", "note": ""},
    {"id": "anatolia-cilicia", "civ": "anatolia", "zh": "奇里乞亚亚美尼亚王国", "orig": "Armenian Cilicia",
     "start": 1198, "end": 1375, "capital": "西斯", "lon": 35.580, "lat": 37.270,
     "source": SRC_COMMON, "confidence": "medium", "note": "与罗姆苏丹国沿海岸并立"},
    {"id": "anatolia-trebizond", "civ": "anatolia", "zh": "特拉布宗帝国", "orig": "Empire of Trebizond",
     "start": 1204, "end": 1461, "capital": "特拉布宗", "lon": 39.813, "lat": 40.869,
     "source": SRC_COMMON, "confidence": "medium", "note": "第四次十字军陷君堡后分立的拜占庭遗国"},
    {"id": "anatolia-ottoman", "civ": "anatolia", "zh": "奥斯曼帝国", "orig": "Ottoman Empire",
     "start": 1299, "end": 1923, "capital": "君士坦丁堡", "lon": 28.980, "lat": 41.014,
     "source": SRC_COMMON, "confidence": "high", "note": "1453 年定都君士坦丁堡；此前先后居瑟于特、布尔萨"},

    # ── 希腊 greece ────────────────────────────────────────────────────
    {"id": "greece-minoan", "civ": "greece", "zh": "米诺斯文明", "orig": "Minoan",
     "start": -2700, "end": -1600, "capital": "克诺索斯", "lon": 25.163, "lat": 35.298,
     "source": SRC_ARCH, "confidence": "medium", "note": "克里特岛文明；线形文字乙尚未解读为希腊语"},
    {"id": "greece-mycenaean", "civ": "greece", "zh": "迈锡尼文明", "orig": "Mycenaean",
     "start": -1600, "end": -1100, "capital": "迈锡尼", "lon": 22.756, "lat": 37.731,
     "source": SRC_ARCH, "confidence": "medium", "note": "线形文字乙已释读为早期希腊语"},
    {"id": "greece-dark-age", "civ": "greece", "zh": "希腊黑暗时代", "orig": "Greek Dark Ages",
     "start": -1100, "end": -800, "capital": "雅典", "lon": 23.728, "lat": 37.984,
     "source": SRC_COMMON, "confidence": "low", "note": "文字遗存稀少，纪年依陶器分期"},
    {"id": "greece-archaic", "civ": "greece", "zh": "古风时代", "orig": "Archaic Period",
     "start": -800, "end": -500, "capital": "雅典", "lon": 23.728, "lat": 37.984,
     "source": SRC_COMMON, "confidence": "medium", "note": "城邦兴起与殖民扩张期"},
    {"id": "greece-classical", "civ": "greece", "zh": "古典城邦时代", "orig": "Classical Greece",
     "start": -500, "end": -338, "capital": "雅典", "lon": 23.728, "lat": 37.984,
     "source": SRC_COMMON, "confidence": "high", "note": "雅典、斯巴达、忒拜先后争霸，城邦并立"},
    {"id": "greece-argead", "civ": "greece", "zh": "阿吉德马其顿", "orig": "Argead Macedon",
     "start": -338, "end": -301, "capital": "佩拉", "lon": 22.517, "lat": 40.758,
     "source": SRC_COMMON, "confidence": "high", "note": "喀罗尼亚战后希腊入马其顿霸权；亚历山大东侵"},
    {"id": "greece-antigonid", "civ": "greece", "zh": "安提柯王朝", "orig": "Antigonid Dynasty",
     "start": -301, "end": -168, "capital": "佩拉", "lon": 22.517, "lat": 40.758,
     "source": SRC_COMMON, "confidence": "medium", "note": "继业者战争后马其顿本土王朝"},
    {"id": "greece-achaean", "civ": "greece", "zh": "亚该亚同盟", "orig": "Achaean League",
     "start": -168, "end": -146, "capital": "科林斯", "lon": 22.951, "lat": 37.940,
     "source": SRC_COMMON, "confidence": "medium", "note": "马其顿败亡后伯罗奔尼撒诸邦同盟"},
    {"id": "greece-roman", "civ": "greece", "zh": "罗马统治希腊", "orig": "Roman Greece",
     "start": -146, "end": 395, "capital": "雅典", "lon": 23.728, "lat": 37.984,
     "source": SRC_COMMON, "confidence": "high", "note": "146 年科林斯毁后希腊并入罗马行省体系"},
    {"id": "greece-byzantine", "civ": "greece", "zh": "拜占庭希腊", "orig": "Byzantine Greece",
     "start": 395, "end": 1204, "capital": "君士坦丁堡", "lon": 28.980, "lat": 41.014,
     "source": SRC_COMMON, "confidence": "medium", "note": ""},
    {"id": "greece-latin", "civ": "greece", "zh": "拉丁统治时期", "orig": "Frankokratia",
     "start": 1204, "end": 1456, "capital": "雅典", "lon": 23.728, "lat": 37.984,
     "source": SRC_COMMON, "confidence": "medium", "note": "第四次十字军后法兰克诸领主割据希腊"},
    {"id": "greece-ottoman", "civ": "greece", "zh": "奥斯曼希腊", "orig": "Ottoman Greece",
     "start": 1456, "end": 1830, "capital": "雅典", "lon": 23.728, "lat": 37.984,
     "source": SRC_COMMON, "confidence": "medium", "note": "1830 年希腊独立承认为止"},
]

DYNASTIES += [
    # ── 罗马-意大利 rome ────────────────────────────────────────────────
    {"id": "rome-kingdom", "civ": "rome", "zh": "罗马王政", "orig": "Regal Rome",
     "start": -753, "end": -509, "capital": "罗马", "lon": 12.670, "lat": 41.969,
     "source": SRC_TRAD, "confidence": "medium", "note": "建城年为传统纪年，考古层位对应铁器时代早期"},
    {"id": "rome-republic", "civ": "rome", "zh": "罗马共和国", "orig": "Roman Republic",
     "start": -509, "end": -27, "capital": "罗马", "lon": 12.670, "lat": 41.969,
     "source": SRC_COMMON, "confidence": "high", "note": "末叶前三头、后三头内战渐入帝制"},
    {"id": "rome-principate", "civ": "rome", "zh": "罗马帝国前期（元首制）", "orig": "Principate",
     "start": -27, "end": 284, "capital": "罗马", "lon": 12.670, "lat": 41.969,
     "source": SRC_COMMON, "confidence": "high", "note": "屋大维获奥古斯都号为帝制开端"},
    {"id": "rome-dominate", "civ": "rome", "zh": "晚期罗马帝国（君主制）", "orig": "Dominate",
     "start": 284, "end": 395, "capital": "米兰", "lon": 9.190, "lat": 45.464,
     "source": SRC_COMMON, "confidence": "medium", "note": "戴克里先改革后宫廷多驻米兰"},
    {"id": "rome-western", "civ": "rome", "zh": "西罗马帝国", "orig": "Western Roman Empire",
     "start": 395, "end": 476, "capital": "拉文纳", "lon": 12.200, "lat": 44.417,
     "source": SRC_COMMON, "confidence": "high", "note": "402 年起西廷迁拉文纳"},
    {"id": "rome-ostrogoth", "civ": "rome", "zh": "东哥特王国", "orig": "Ostrogothic Kingdom",
     "start": 493, "end": 553, "capital": "拉文纳", "lon": 12.200, "lat": 44.417,
     "source": SRC_COMMON, "confidence": "medium", "note": "空档 476 至 493：奥多亚克统治意大利"},
    {"id": "rome-byz-italy", "civ": "rome", "zh": "拜占庭意大利总督区", "orig": "Byzantine Exarchate",
     "start": 553, "end": 568, "capital": "拉文纳", "lon": 12.200, "lat": 44.417,
     "source": SRC_COMMON, "confidence": "medium", "note": "查士丁尼复国意大利之短期直辖期"},
    {"id": "rome-lombard", "civ": "rome", "zh": "伦巴第王国", "orig": "Lombard Kingdom",
     "start": 568, "end": 774, "capital": "帕维亚", "lon": 9.160, "lat": 45.180,
     "source": SRC_COMMON, "confidence": "medium", "note": ""},
    {"id": "rome-papal", "civ": "rome", "zh": "教宗国", "orig": "Papal States",
     "start": 754, "end": 1870, "capital": "罗马", "lon": 12.670, "lat": 41.969,
     "source": SRC_COMMON, "confidence": "high", "note": "与北意诸邦、海上共和国长期并立"},
    {"id": "rome-two-sicilies", "civ": "rome", "zh": "那不勒斯王国（两西西里）", "orig": "Kingdom of Naples",
     "start": 1282, "end": 1816, "capital": "那不勒斯", "lon": 14.268, "lat": 40.852,
     "source": SRC_COMMON, "confidence": "medium", "note": "西西里晚祷战争后南意分立一系"},
    {"id": "rome-venice", "civ": "rome", "zh": "威尼斯共和国", "orig": "Republic of Venice",
     "start": 697, "end": 1797, "capital": "威尼斯", "lon": 12.330, "lat": 45.440,
     "source": SRC_COMMON, "confidence": "medium", "note": "并立：海上共和国，非意大利本土继承链"},
    {"id": "rome-italy", "civ": "rome", "zh": "意大利王国", "orig": "Kingdom of Italy",
     "start": 1861, "end": 1946, "capital": "罗马", "lon": 12.670, "lat": 41.969,
     "source": SRC_COMMON, "confidence": "high", "note": "1870 年取罗马为都；1946 年改为共和国"},

    # ── 波斯 persia ─────────────────────────────────────────────────────
    {"id": "persia-elam", "civ": "persia", "zh": "埃兰王国", "orig": "Elam",
     "start": -2700, "end": -539, "capital": "苏萨", "lon": 48.250, "lat": 32.190,
     "source": SRC_COMMON, "confidence": "medium", "note": "两伊边境古文明，与两河诸王朝屡有兵革"},
    {"id": "persia-media", "civ": "persia", "zh": "米底王国", "orig": "Media",
     "start": -728, "end": -550, "capital": "埃克巴坦那", "lon": 48.310, "lat": 34.800,
     "source": SRC_COMMON, "confidence": "medium", "note": "与新巴比伦共灭亚述"},
    {"id": "persia-achaemenid", "civ": "persia", "zh": "阿契美尼德王朝", "orig": "Achaemenid Dynasty",
     "start": -550, "end": -330, "capital": "波斯波利斯", "lon": 52.890, "lat": 29.930,
     "source": SRC_COMMON, "confidence": "high", "note": "首个横跨三洲的波斯大帝国"},
    {"id": "persia-seleucid", "civ": "persia", "zh": "塞琉古统治波斯", "orig": "Seleucid Persia",
     "start": -312, "end": -247, "capital": "苏萨", "lon": 48.250, "lat": 32.190,
     "source": SRC_COMMON, "confidence": "medium", "note": "空档 -330 至 -312：亚历山大及其子嗣初治期"},
    {"id": "persia-parthian", "civ": "persia", "zh": "安息（帕提亚）", "orig": "Parthian Empire",
     "start": -247, "end": 224, "capital": "雷伊", "lon": 51.440, "lat": 35.600,
     "source": SRC_COMMON, "confidence": "high", "note": "与罗马长期拉锯两河"},
    {"id": "persia-sasanian", "civ": "persia", "zh": "萨珊王朝", "orig": "Sasanian Empire",
     "start": 224, "end": 651, "capital": "泰西封", "lon": 44.580, "lat": 33.090,
     "source": SRC_COMMON, "confidence": "high", "note": ""},
    {"id": "persia-tahirid", "civ": "persia", "zh": "塔希尔王朝", "orig": "Tahirid Dynasty",
     "start": 821, "end": 873, "capital": "梅尔夫", "lon": 62.190, "lat": 37.660,
     "source": SRC_COMMON, "confidence": "medium", "note": "空档 651 至 821：阿拉伯哈里发直辖与诸倭马亚总督期"},
    {"id": "persia-saffarid", "civ": "persia", "zh": "萨法尔王朝", "orig": "Saffarid Dynasty",
     "start": 867, "end": 903, "capital": "扎兰季", "lon": 61.870, "lat": 31.030,
     "source": SRC_COMMON, "confidence": "medium", "note": "与塔希尔后期在东部并立"},
    {"id": "persia-samanid", "civ": "persia", "zh": "萨曼王朝", "orig": "Samanid Dynasty",
     "start": 874, "end": 999, "capital": "布哈拉", "lon": 64.429, "lat": 39.770,
     "source": SRC_COMMON, "confidence": "high", "note": "波斯文化复兴第一高峰"},
    {"id": "persia-buyid", "civ": "persia", "zh": "白益王朝", "orig": "Buyid Dynasty",
     "start": 934, "end": 1062, "capital": "雷伊", "lon": 51.440, "lat": 35.600,
     "source": SRC_COMMON, "confidence": "medium", "note": "里海南部山民波斯人政权，控巴格达哈里发"},
    {"id": "persia-ghaznavid", "civ": "persia", "zh": "加兹尼王朝", "orig": "Ghaznavid Dynasty",
     "start": 977, "end": 1186, "capital": "加兹尼", "lon": 68.330, "lat": 33.550,
     "source": SRC_COMMON, "confidence": "medium", "note": "突厥裔，据阿富汗与印度西北"},
    {"id": "persia-seljuk", "civ": "persia", "zh": "塞尔柱帝国", "orig": "Seljuk Empire",
     "start": 1037, "end": 1194, "capital": "伊斯法罕", "lon": 51.670, "lat": 32.650,
     "source": SRC_COMMON, "confidence": "high", "note": ""},
    {"id": "persia-ilkhanid", "civ": "persia", "zh": "伊尔汗国", "orig": "Ilkhanate",
     "start": 1256, "end": 1335, "capital": "大不里士", "lon": 46.290, "lat": 38.080,
     "source": SRC_COMMON, "confidence": "high", "note": "空档 1194 至 1256：花剌子模与蒙古西征初占期"},
    {"id": "persia-timurid", "civ": "persia", "zh": "帖木儿帝国", "orig": "Timurid Empire",
     "start": 1370, "end": 1507, "capital": "撒马尔罕", "lon": 66.960, "lat": 39.650,
     "source": SRC_COMMON, "confidence": "high", "note": "空档 1335 至 1370：伊尔汗国崩解后诸小王朝分立"},
    {"id": "persia-safavid", "civ": "persia", "zh": "萨法维王朝", "orig": "Safavid Dynasty",
     "start": 1501, "end": 1736, "capital": "伊斯法罕", "lon": 51.670, "lat": 32.650,
     "source": SRC_COMMON, "confidence": "high", "note": "近代波斯版图奠基者，定什叶派为国教"},
    {"id": "persia-qajar", "civ": "persia", "zh": "卡扎尔王朝", "orig": "Qajar Dynasty",
     "start": 1789, "end": 1925, "capital": "德黑兰", "lon": 51.420, "lat": 35.690,
     "source": SRC_COMMON, "confidence": "high", "note": "空档 1736 至 1789：阿夫沙尔、赞德两朝相继"},
]

DYNASTIES += [
    # ── 中亚 central_asia ────────────────────────────────────────────────
    {"id": "central_asia-bmac", "civ": "central_asia", "zh": "巴克特里亚-马尔吉阿纳文化", "orig": "BMAC",
     "start": -2200, "end": -1700, "capital": "梅尔夫", "lon": 62.190, "lat": 37.660,
     "source": SRC_ARCH, "confidence": "low", "note": "青铜时代绿洲文化，都城为后世梅尔夫概位"},
    {"id": "central_asia-sogdian", "civ": "central_asia", "zh": "粟特城邦联盟", "orig": "Sogdiana",
     "start": -700, "end": 700, "capital": "片治肯特", "lon": 68.310, "lat": 39.480,
     "source": SRC_COMMON, "confidence": "medium", "note": "泽拉夫善河诸城邦并立，商路枢纽"},
    {"id": "central_asia-yuezhi", "civ": "central_asia", "zh": "月氏", "orig": "Yuezhi",
     "start": -200, "end": 30, "capital": "巴尔赫", "lon": 67.100, "lat": 36.750,
     "source": SRC_TRAD, "confidence": "low", "note": "西迁大夏后分五部翕侯；纪年依《史记》与希腊记载互参"},
    {"id": "central_asia-kushan", "civ": "central_asia", "zh": "贵霜帝国", "orig": "Kushan Empire",
     "start": 30, "end": 375, "capital": "白沙瓦", "lon": 71.580, "lat": 34.020,
     "source": SRC_COMMON, "confidence": "high", "note": "自中亚南下，跨阿姆河与印度河"},
    {"id": "central_asia-hephthalite", "civ": "central_asia", "zh": "嚈哒汗国", "orig": "Hephthalite",
     "start": 440, "end": 560, "capital": "巴尔赫", "lon": 67.100, "lat": 36.750,
     "source": SRC_COMMON, "confidence": "medium", "note": "白匈奴；与萨珊、笈多争雄"},
    {"id": "central_asia-turkic", "civ": "central_asia", "zh": "突厥汗国", "orig": "Turkic Khaganate",
     "start": 552, "end": 744, "capital": "哈拉和林", "lon": 102.837, "lat": 47.192,
     "source": SRC_TRAD, "confidence": "medium", "note": "583 年后东西分汗，牙庭概在鄂尔浑河谷"},
    {"id": "central_asia-uyghur", "civ": "central_asia", "zh": "回鹘汗国", "orig": "Uyghur Khaganate",
     "start": 744, "end": 840, "capital": "哈拉和林", "lon": 102.837, "lat": 47.192,
     "source": SRC_TRAD, "confidence": "medium", "note": ""},
    {"id": "central_asia-karakhanid", "civ": "central_asia", "zh": "喀喇汗国", "orig": "Karakhanid",
     "start": 840, "end": 1212, "capital": "巴拉沙衮", "lon": 75.300, "lat": 42.750,
     "source": SRC_COMMON, "confidence": "medium", "note": "东西两汗分治，巴拉沙衮为副牙"},
    {"id": "central_asia-khwarazm", "civ": "central_asia", "zh": "花剌子模王朝", "orig": "Khwarazmian",
     "start": 1077, "end": 1231, "capital": "玉龙杰赤", "lon": 61.830, "lat": 41.500,
     "source": SRC_COMMON, "confidence": "medium", "note": "末叶为蒙古西征所灭"},
    {"id": "central_asia-chagatai", "civ": "central_asia", "zh": "察合台汗国", "orig": "Chagatai Khanate",
     "start": 1222, "end": 1570, "capital": "阿力麻里", "lon": 80.310, "lat": 44.000,
     "source": SRC_COMMON, "confidence": "medium", "note": "后分裂为东西两部"},
    {"id": "central_asia-shaybanid", "civ": "central_asia", "zh": "布哈拉汗国（昔班尼朝）", "orig": "Shaybanid",
     "start": 1500, "end": 1785, "capital": "布哈拉", "lon": 64.429, "lat": 39.770,
     "source": SRC_COMMON, "confidence": "medium", "note": ""},
    {"id": "central_asia-khiva", "civ": "central_asia", "zh": "希瓦汗国", "orig": "Khanate of Khiva",
     "start": 1511, "end": 1920, "capital": "希瓦", "lon": 60.360, "lat": 41.380,
     "source": SRC_COMMON, "confidence": "medium", "note": "与布哈拉汗国长期并立"},
    {"id": "central_asia-kokand", "civ": "central_asia", "zh": "浩罕汗国", "orig": "Khanate of Kokand",
     "start": 1709, "end": 1876, "capital": "浩罕", "lon": 70.930, "lat": 40.530,
     "source": SRC_COMMON, "confidence": "medium", "note": ""},
    {"id": "central_asia-dzungar", "civ": "central_asia", "zh": "准噶尔汗国", "orig": "Dzungar Khanate",
     "start": 1634, "end": 1757, "capital": "伊犁", "lon": 81.320, "lat": 43.910,
     "source": SRC_TRAD, "confidence": "medium", "note": "卫拉特蒙古联盟式政权，穹庐为庭，伊犁河谷概位"},

    # ── 印度 india ───────────────────────────────────────────────────────
    {"id": "india-indus", "civ": "india", "zh": "印度河文明", "orig": "Indus Valley Civilisation",
     "start": -3300, "end": -1500, "capital": "摩亨佐-达罗", "lon": 68.140, "lat": 27.330,
     "source": SRC_ARCH, "confidence": "medium", "note": "哈拉帕与摩亨佐-达罗双城并立，本表取后者概位"},
    {"id": "india-vedic", "civ": "india", "zh": "吠陀文化", "orig": "Vedic Period",
     "start": -1500, "end": -600, "capital": "象城", "lon": None, "lat": None,
     "source": SRC_ARCH, "confidence": "low", "note": "部落联盟阶段，都城故址无定论，坐标留空"},
    {"id": "india-kuru", "civ": "india", "zh": "俱卢王国", "orig": "Kuru Kingdom",
     "start": -1200, "end": -500, "capital": "象城", "lon": None, "lat": None,
     "source": SRC_TRAD, "confidence": "low", "note": "史诗《摩诃婆罗多》所系部族邦国，城址未定"},
    {"id": "india-haryanka", "civ": "india", "zh": "诃黎央卡王朝", "orig": "Haryanka Dynasty",
     "start": -544, "end": -413, "capital": "王舍城", "lon": 85.420, "lat": 25.030,
     "source": SRC_COMMON, "confidence": "medium", "note": "频毗娑罗至阿阇世一系"},
    {"id": "india-shishunaga", "civ": "india", "zh": "湿术那伽王朝", "orig": "Shishunaga Dynasty",
     "start": -413, "end": -345, "capital": "华氏城", "lon": 85.140, "lat": 25.600,
     "source": SRC_COMMON, "confidence": "medium", "note": ""},
    {"id": "india-nanda", "civ": "india", "zh": "难陀王朝", "orig": "Nanda Dynasty",
     "start": -345, "end": -322, "capital": "华氏城", "lon": 85.140, "lat": 25.600,
     "source": SRC_COMMON, "confidence": "medium", "note": ""},
    {"id": "india-maurya", "civ": "india", "zh": "孔雀王朝", "orig": "Maurya Empire",
     "start": -322, "end": -185, "capital": "华氏城", "lon": 85.140, "lat": 25.600,
     "source": SRC_COMMON, "confidence": "high", "note": "阿育王时期版图近全印"},
    {"id": "india-shunga", "civ": "india", "zh": "巽伽王朝", "orig": "Shunga Dynasty",
     "start": -185, "end": -73, "capital": "华氏城", "lon": 85.140, "lat": 25.600,
     "source": SRC_COMMON, "confidence": "medium", "note": ""},
    {"id": "india-satavahana", "civ": "india", "zh": "萨塔瓦哈纳王朝", "orig": "Satavahana Dynasty",
     "start": -30, "end": 220, "capital": "阿玛拉瓦蒂", "lon": 80.360, "lat": 16.580,
     "source": SRC_COMMON, "confidence": "medium", "note": "德干高原政权，与西北塞种对峙"},
    {"id": "india-gupta", "civ": "india", "zh": "笈多王朝", "orig": "Gupta Empire",
     "start": 320, "end": 550, "capital": "华氏城", "lon": 85.140, "lat": 25.600,
     "source": SRC_COMMON, "confidence": "high", "note": "印度古典文化黄金时代"},
    {"id": "india-vardhana", "civ": "india", "zh": "伐弹那王朝", "orig": "Vardhana Dynasty",
     "start": 606, "end": 647, "capital": "曲女城", "lon": 79.980, "lat": 26.890,
     "source": SRC_COMMON, "confidence": "medium", "note": "戒日王一统北印"},
    {"id": "india-pala", "civ": "india", "zh": "波罗王朝", "orig": "Pala Dynasty",
     "start": 750, "end": 1162, "capital": "毗诃罗普尔", "lon": 90.420, "lat": 23.990,
     "source": SRC_COMMON, "confidence": "medium", "note": "孟加拉地区，佛教东传后台"},
    {"id": "india-rashtrakuta", "civ": "india", "zh": "拉什特拉库塔王朝", "orig": "Rashtrakuta",
     "start": 753, "end": 982, "capital": "埃洛拉", "lon": 75.000, "lat": 20.020,
     "source": SRC_COMMON, "confidence": "medium", "note": "德干强权，与波罗、普拉提哈拉三分北印"},
    {"id": "india-chola", "civ": "india", "zh": "朱罗王朝", "orig": "Chola Dynasty",
     "start": 848, "end": 1279, "capital": "坦贾武尔", "lon": 79.140, "lat": 10.790,
     "source": SRC_COMMON, "confidence": "high", "note": "跨海经营孟加拉湾与东南亚"},
    {"id": "india-vijayanagara", "civ": "india", "zh": "维查耶纳伽尔帝国", "orig": "Vijayanagara",
     "start": 1336, "end": 1646, "capital": "亨比", "lon": 76.470, "lat": 15.330,
     "source": SRC_COMMON, "confidence": "high", "note": "南印抵抗德里苏丹诸朝的印度教大国"},
    {"id": "india-delhi-sultanate", "civ": "india", "zh": "德里苏丹国", "orig": "Delhi Sultanate",
     "start": 1206, "end": 1526, "capital": "德里", "lon": 77.210, "lat": 28.610,
     "source": SRC_COMMON, "confidence": "high", "note": "含奴隶、卡尔吉、图格鲁克、赛义德、洛迪五朝"},
    {"id": "india-mughal", "civ": "india", "zh": "莫卧儿帝国", "orig": "Mughal Empire",
     "start": 1526, "end": 1857, "capital": "阿格拉", "lon": 78.010, "lat": 27.180,
     "source": SRC_COMMON, "confidence": "high", "note": "后期京城迁德里；本表取前期阿格拉"},
    {"id": "india-maratha", "civ": "india", "zh": "马拉塔帝国", "orig": "Maratha Empire",
     "start": 1674, "end": 1818, "capital": "浦那", "lon": 73.860, "lat": 18.520,
     "source": SRC_COMMON, "confidence": "medium", "note": "西印度教联盟，与莫卧儿、英国先后争雄"},
]

DYNASTIES += [
    # ── 东亚 east_asia：中国序列 ────────────────────────────────────────
    {"id": "east_asia-xia", "civ": "east_asia", "zh": "夏朝", "orig": "Xia Dynasty",
     "start": -2070, "end": -1600, "capital": "二里头", "lon": 112.700, "lat": 34.620,
     "source": SRC_TRAD, "confidence": "medium", "note": "传统纪年 + 二里头考古对拍；夏商分界学界有两说"},
    {"id": "east_asia-shang", "civ": "east_asia", "zh": "商朝", "orig": "Shang Dynasty",
     "start": -1600, "end": -1046, "capital": "安阳", "lon": 114.390, "lat": 36.100,
     "source": SRC_TRAD, "confidence": "high", "note": "盘庚迁殷后居殷墟"},
    {"id": "east_asia-western-zhou", "civ": "east_asia", "zh": "西周", "orig": "Western Zhou",
     "start": -1046, "end": -771, "capital": "镐京", "lon": 108.940, "lat": 34.340,
     "source": SRC_TRAD, "confidence": "high", "note": "武王伐纣之年依夏商周断代工程口径"},
    {"id": "east_asia-spring-autumn", "civ": "east_asia", "zh": "春秋时期", "orig": "Spring and Autumn",
     "start": -770, "end": -476, "capital": "洛邑", "lon": 112.450, "lat": 34.620,
     "source": SRC_TRAD, "confidence": "high", "note": "周天子居洛邑，诸侯霸政迭兴"},
    {"id": "east_asia-warring-states", "civ": "east_asia", "zh": "战国时期", "orig": "Warring States",
     "start": -475, "end": -221, "capital": "咸阳", "lon": 108.710, "lat": 34.360,
     "source": SRC_TRAD, "confidence": "medium", "note": "末段以秦都概位列之"},
    {"id": "east_asia-qin", "civ": "east_asia", "zh": "秦朝", "orig": "Qin Dynasty",
     "start": -221, "end": -207, "capital": "咸阳", "lon": 108.710, "lat": 34.360,
     "source": SRC_TRAD, "confidence": "high", "note": ""},
    {"id": "east_asia-western-han", "civ": "east_asia", "zh": "西汉", "orig": "Western Han",
     "start": -202, "end": 8, "capital": "长安", "lon": 108.940, "lat": 34.340,
     "source": SRC_TRAD, "confidence": "high", "note": "前206 年称汉王，前202 年称帝"},
    {"id": "east_asia-xin", "civ": "east_asia", "zh": "新朝", "orig": "Xin Dynasty",
     "start": 9, "end": 23, "capital": "长安", "lon": 108.940, "lat": 34.340,
     "source": SRC_TRAD, "confidence": "medium", "note": "王莽代汉"},
    {"id": "east_asia-eastern-han", "civ": "east_asia", "zh": "东汉", "orig": "Eastern Han",
     "start": 25, "end": 220, "capital": "洛阳", "lon": 112.450, "lat": 34.620,
     "source": SRC_TRAD, "confidence": "high", "note": ""},
    {"id": "east_asia-three-kingdoms", "civ": "east_asia", "zh": "三国", "orig": "Three Kingdoms",
     "start": 220, "end": 280, "capital": "洛阳", "lon": 112.450, "lat": 34.620,
     "source": SRC_TRAD, "confidence": "medium", "note": "魏蜀吴并立，本表取魏都概位"},
    {"id": "east_asia-jin", "civ": "east_asia", "zh": "晋朝", "orig": "Jin Dynasty",
     "start": 280, "end": 420, "capital": "洛阳", "lon": 112.450, "lat": 34.620,
     "source": SRC_TRAD, "confidence": "medium", "note": "266 年司马炎代魏，280 年灭吴统一；东晋南迁建康"},
    {"id": "east_asia-northern-southern", "civ": "east_asia", "zh": "南北朝", "orig": "Northern and Southern",
     "start": 420, "end": 589, "capital": "建康", "lon": 118.780, "lat": 32.060,
     "source": SRC_TRAD, "confidence": "medium", "note": "南北对峙，本表取南朝都城建康概位"},
    {"id": "east_asia-sui", "civ": "east_asia", "zh": "隋朝", "orig": "Sui Dynasty",
     "start": 581, "end": 618, "capital": "长安", "lon": 108.940, "lat": 34.340,
     "source": SRC_TRAD, "confidence": "high", "note": "大兴城即唐长安前身"},
    {"id": "east_asia-tang", "civ": "east_asia", "zh": "唐朝", "orig": "Tang Dynasty",
     "start": 618, "end": 907, "capital": "长安", "lon": 108.940, "lat": 34.340,
     "source": SRC_TRAD, "confidence": "high", "note": ""},
    {"id": "east_asia-five-dynasties", "civ": "east_asia", "zh": "五代十国", "orig": "Five Dynasties",
     "start": 907, "end": 979, "capital": "开封", "lon": 114.350, "lat": 34.800,
     "source": SRC_TRAD, "confidence": "medium", "note": "中原五代相继，南方十国并立"},
    {"id": "east_asia-song", "civ": "east_asia", "zh": "宋朝", "orig": "Song Dynasty",
     "start": 960, "end": 1279, "capital": "开封", "lon": 114.350, "lat": 34.800,
     "source": SRC_TRAD, "confidence": "high", "note": "南宋都临安；与辽、金、西夏长期并立"},
    {"id": "east_asia-yuan", "civ": "east_asia", "zh": "元朝", "orig": "Yuan Dynasty",
     "start": 1271, "end": 1368, "capital": "大都", "lon": 116.400, "lat": 39.900,
     "source": SRC_TRAD, "confidence": "high", "note": "1206 年成吉思汗建蒙古国，1271 年定国号元"},
    {"id": "east_asia-ming", "civ": "east_asia", "zh": "明朝", "orig": "Ming Dynasty",
     "start": 1368, "end": 1644, "capital": "北京", "lon": 116.400, "lat": 39.900,
     "source": SRC_TRAD, "confidence": "high", "note": "明初都南京，1421 年迁北京"},
    {"id": "east_asia-qing", "civ": "east_asia", "zh": "清朝", "orig": "Qing Dynasty",
     "start": 1636, "end": 1912, "capital": "北京", "lon": 116.400, "lat": 39.900,
     "source": SRC_TRAD, "confidence": "high", "note": "1616 年后金，1636 年改清，1644 年入关"},
    # 日本
    {"id": "east_asia-yamato", "civ": "east_asia", "zh": "大和王权", "orig": "Yamato",
     "start": 300, "end": 710, "capital": "大阪", "lon": 135.500, "lat": 34.690,
     "source": SRC_TRAD, "confidence": "medium", "note": "古坟时代；仁德天皇陵所在大阪平原概位"},
    {"id": "east_asia-heian", "civ": "east_asia", "zh": "平安时代", "orig": "Heian Period",
     "start": 794, "end": 1185, "capital": "京都", "lon": 135.768, "lat": 35.012,
     "source": SRC_TRAD, "confidence": "high", "note": "空档 710 至 794：奈良时代"},
    {"id": "east_asia-kamakura", "civ": "east_asia", "zh": "镰仓幕府", "orig": "Kamakura Shogunate",
     "start": 1185, "end": 1333, "capital": "镰仓", "lon": 139.550, "lat": 35.320,
     "source": SRC_TRAD, "confidence": "medium", "note": ""},
    {"id": "east_asia-edo", "civ": "east_asia", "zh": "江户幕府", "orig": "Edo Shogunate",
     "start": 1603, "end": 1868, "capital": "东京", "lon": 139.692, "lat": 35.689,
     "source": SRC_TRAD, "confidence": "high", "note": "空档 1333 至 1603：室町、战国时代"},
    # 朝鲜半岛
    {"id": "east_asia-goryeo", "civ": "east_asia", "zh": "高丽王朝", "orig": "Goryeo Dynasty",
     "start": 918, "end": 1392, "capital": "开城", "lon": 126.550, "lat": 37.970,
     "source": SRC_TRAD, "confidence": "high", "note": ""},
    {"id": "east_asia-joseon", "civ": "east_asia", "zh": "朝鲜王朝", "orig": "Joseon Dynasty",
     "start": 1392, "end": 1910, "capital": "首尔", "lon": 126.980, "lat": 37.570,
     "source": SRC_TRAD, "confidence": "high", "note": "1394 年定都汉阳（今首尔）"},

    # ── 东南亚 se_asia ──────────────────────────────────────────────────
    {"id": "se_asia-funan", "civ": "se_asia", "zh": "扶南王国", "orig": "Funan",
     "start": -50, "end": 550, "capital": "波罗勉", "lon": 115.300, "lat": 11.800,
     "source": SRC_TRAD, "confidence": "low", "note": "中国史籍所载中南半岛古国，都城故址推定"},
    {"id": "se_asia-chenla", "civ": "se_asia", "zh": "真腊", "orig": "Chenla",
     "start": 550, "end": 802, "capital": "伊奢那城", "lon": 105.000, "lat": 12.500,
     "source": SRC_TRAD, "confidence": "low", "note": "6 世纪中叶兼并扶南；城址为史籍推定概位"},
    {"id": "se_asia-angkor", "civ": "se_asia", "zh": "吴哥王朝（高棉帝国）", "orig": "Khmer Empire",
     "start": 802, "end": 1431, "capital": "吴哥", "lon": 103.870, "lat": 13.410,
     "source": SRC_COMMON, "confidence": "high", "note": "阇耶跋摩二世即位为神王开端"},
    {"id": "se_asia-champa", "civ": "se_asia", "zh": "占婆", "orig": "Champa",
     "start": 192, "end": 1832, "capital": "美山", "lon": 108.100, "lat": 15.700,
     "source": SRC_COMMON, "confidence": "medium", "note": "沿海诸邦合称，1832 年为越南吞并"},
    {"id": "se_asia-dai-viet", "civ": "se_asia", "zh": "大越国", "orig": "Đại Việt",
     "start": 968, "end": 1804, "capital": "河内", "lon": 105.850, "lat": 21.030,
     "source": SRC_TRAD, "confidence": "high", "note": "丁部领建大瞿越，后世历黎、李、陈、黎诸朝"},
    {"id": "se_asia-lan-xang", "civ": "se_asia", "zh": "澜沧王国", "orig": "Lan Xang",
     "start": 1353, "end": 1707, "capital": "琅勃拉邦", "lon": 102.136, "lat": 19.890,
     "source": SRC_COMMON, "confidence": "medium", "note": "1707 年后分裂为琅勃拉邦、万象、占巴塞"},
    {"id": "se_asia-sukhothai", "civ": "se_asia", "zh": "素可泰王国", "orig": "Sukhothai",
     "start": 1238, "end": 1438, "capital": "素可泰", "lon": 99.700, "lat": 17.020,
     "source": SRC_COMMON, "confidence": "medium", "note": "泰人首个独立王国"},
    {"id": "se_asia-ayutthaya", "civ": "se_asia", "zh": "阿瑜陀耶王朝", "orig": "Ayutthaya",
     "start": 1350, "end": 1767, "capital": "阿瑜陀耶", "lon": 100.570, "lat": 14.350,
     "source": SRC_COMMON, "confidence": "high", "note": ""},
    {"id": "se_asia-pagan", "civ": "se_asia", "zh": "蒲甘王朝", "orig": "Pagan Kingdom",
     "start": 849, "end": 1287, "capital": "蒲甘", "lon": 94.860, "lat": 21.170,
     "source": SRC_COMMON, "confidence": "high", "note": "缅甸首个统一王朝"},
    {"id": "se_asia-toungoo", "civ": "se_asia", "zh": "东吁王朝", "orig": "Toungoo Dynasty",
     "start": 1531, "end": 1752, "capital": "勃固", "lon": 96.480, "lat": 17.320,
     "source": SRC_COMMON, "confidence": "medium", "note": ""},
    {"id": "se_asia-konbaung", "civ": "se_asia", "zh": "贡榜王朝", "orig": "Konbaung Dynasty",
     "start": 1752, "end": 1885, "capital": "曼德勒", "lon": 96.080, "lat": 21.980,
     "source": SRC_COMMON, "confidence": "medium", "note": "缅甸最后一个王朝"},
    {"id": "se_asia-srivijaya", "civ": "se_asia", "zh": "室利佛逝", "orig": "Srivijaya",
     "start": 650, "end": 1377, "capital": "巨港", "lon": 104.750, "lat": -2.990,
     "source": SRC_COMMON, "confidence": "medium", "note": "苏门答腊海上贸易强国，控马六甲海峡"},
    {"id": "se_asia-majapahit", "civ": "se_asia", "zh": "满者伯夷", "orig": "Majapahit",
     "start": 1293, "end": 1527, "capital": "特鲁武兰", "lon": 112.420, "lat": -7.530,
     "source": SRC_COMMON, "confidence": "medium", "note": "爪哇岛国联盟，势力及于巴厘与东部群岛"},
]

DYNASTIES += [
    # ── 美洲 america ─────────────────────────────────────────────────────
    {"id": "america-olmec", "civ": "america", "zh": "奥尔梅克文明", "orig": "Olmec",
     "start": -1600, "end": -400, "capital": "拉文塔", "lon": -93.620, "lat": 18.180,
     "source": SRC_ARCH, "confidence": "medium", "note": "中美洲母文化；巨像祭祀中心"},
    {"id": "america-caral", "civ": "america", "zh": "卡拉尔（小北文明）", "orig": "Caral / Norte Chico",
     "start": -2600, "end": -2000, "capital": "卡拉尔", "lon": -77.520, "lat": -10.890,
     "source": SRC_ARCH, "confidence": "medium", "note": "安第斯最早期城市文明"},
    {"id": "america-chavin", "civ": "america", "zh": "查文文化", "orig": "Chavín Culture",
     "start": -900, "end": -200, "capital": "查文", "lon": -77.190, "lat": -9.590,
     "source": SRC_ARCH, "confidence": "medium", "note": "安第斯早期宗教崇拜体系"},
    {"id": "america-zapotec", "civ": "america", "zh": "萨波特克文明", "orig": "Zapotec",
     "start": -700, "end": 700, "capital": "蒙特阿尔班", "lon": -96.770, "lat": 17.050,
     "source": SRC_ARCH, "confidence": "medium", "note": "瓦哈卡河谷山城"},
    {"id": "america-moche", "civ": "america", "zh": "莫切文化", "orig": "Moche",
     "start": 100, "end": 800, "capital": "莫切", "lon": -80.030, "lat": -8.170,
     "source": SRC_ARCH, "confidence": "medium", "note": "秘鲁北部海岸灌溉文明"},
    {"id": "america-nazca", "civ": "america", "zh": "纳斯卡文化", "orig": "Nazca",
     "start": -100, "end": 800, "capital": "纳斯卡", "lon": -75.010, "lat": -14.840,
     "source": SRC_ARCH, "confidence": "medium", "note": "南部海岸，地画遗存"},
    {"id": "america-teotihuacan", "civ": "america", "zh": "特奥蒂瓦坎文明", "orig": "Teotihuacan",
     "start": 200, "end": 700, "capital": "特奥蒂瓦坎", "lon": -98.840, "lat": 19.690,
     "source": SRC_ARCH, "confidence": "medium", "note": "墨西哥谷地巨城，日月金字塔"},
    {"id": "america-tiwanaku", "civ": "america", "zh": "蒂瓦纳库文化", "orig": "Tiwanaku",
     "start": 300, "end": 1000, "capital": "蒂瓦纳库", "lon": -68.670, "lat": -16.550,
     "source": SRC_ARCH, "confidence": "medium", "note": "的的喀喀湖南岸高原文明"},
    {"id": "america-wari", "civ": "america", "zh": "瓦里帝国", "orig": "Wari Empire",
     "start": 600, "end": 1000, "capital": "瓦里", "lon": -73.630, "lat": -13.620,
     "source": SRC_ARCH, "confidence": "medium", "note": "秘鲁中部山地扩张政权"},
    {"id": "america-maya", "civ": "america", "zh": "玛雅文明", "orig": "Maya",
     "start": -2000, "end": 1524, "capital": "蒂卡尔", "lon": -89.630, "lat": 17.220,
     "source": SRC_COMMON, "confidence": "high", "note": "城邦并立，古典期 250—900；蒂卡尔为代表城邦"},
    {"id": "america-mississippian", "civ": "america", "zh": "密西西比文化", "orig": "Mississippian",
     "start": 900, "end": 1600, "capital": "卡霍基亚", "lon": -90.060, "lat": 38.570,
     "source": SRC_ARCH, "confidence": "medium", "note": "北美东部土墩社群联盟"},
    {"id": "america-toltec", "civ": "america", "zh": "托尔特克帝国", "orig": "Toltec Empire",
     "start": 900, "end": 1168, "capital": "图拉", "lon": -99.340, "lat": 20.050,
     "source": SRC_COMMON, "confidence": "medium", "note": "墨西哥中部后古典期强权"},
    {"id": "america-aztec", "civ": "america", "zh": "阿兹特克帝国", "orig": "Aztec Empire",
     "start": 1325, "end": 1521, "capital": "特诺奇蒂特兰", "lon": -99.130, "lat": 19.430,
     "source": SRC_COMMON, "confidence": "high", "note": "三方联盟，1521 年为西班牙所灭"},
    {"id": "america-inca", "civ": "america", "zh": "印加帝国", "orig": "Inca Empire",
     "start": 1438, "end": 1533, "capital": "库斯科", "lon": -71.970, "lat": -13.530,
     "source": SRC_COMMON, "confidence": "high", "note": "帕查库特克即位起算扩张期"},

    # ── 非洲 africa ───────────────────────────────────────────────────────
    {"id": "africa-kerma", "civ": "africa", "zh": "凯尔迈文化", "orig": "Kerma Culture",
     "start": -2500, "end": -1500, "capital": "凯尔迈", "lon": 30.720, "lat": 19.620,
     "source": SRC_ARCH, "confidence": "medium", "note": "努比亚青铜时代王国"},
    {"id": "africa-kush", "civ": "africa", "zh": "库施王国", "orig": "Kingdom of Kush",
     "start": -1070, "end": 350, "capital": "麦罗埃", "lon": 33.730, "lat": 16.940,
     "source": SRC_COMMON, "confidence": "medium", "note": "早期都纳帕塔，约前 590 年迁麦罗埃"},
    {"id": "africa-aksum", "civ": "africa", "zh": "阿克苏姆王国", "orig": "Kingdom of Aksum",
     "start": 100, "end": 940, "capital": "阿克苏姆", "lon": 38.720, "lat": 14.130,
     "source": SRC_COMMON, "confidence": "medium", "note": "红海贸易强国，4 世纪基督教化"},
    {"id": "africa-ghana", "civ": "africa", "zh": "加纳帝国", "orig": "Ghana Empire",
     "start": 300, "end": 1240, "capital": "昆比-萨利赫", "lon": -9.180, "lat": 15.770,
     "source": SRC_COMMON, "confidence": "medium", "note": "西非萨赫勒，与今日加纳国非同地"},
    {"id": "africa-kanem", "civ": "africa", "zh": "卡涅姆-博努王国", "orig": "Kanem-Bornu",
     "start": 700, "end": 1900, "capital": "恩加扎尔加穆", "lon": 13.390, "lat": 13.950,
     "source": SRC_COMMON, "confidence": "low", "note": "乍得湖盆地跨洲王国；都城多次迁徙，此为后期概位"},
    {"id": "africa-ife", "civ": "africa", "zh": "伊费王国", "orig": "Ife Kingdom",
     "start": -1000, "end": 1400, "capital": "伊费", "lon": 4.560, "lat": 7.490,
     "source": SRC_ARCH, "confidence": "medium", "note": "约鲁巴文明母城；起始年为考古区间概数"},
    {"id": "africa-swahili", "civ": "africa", "zh": "斯瓦希里城邦", "orig": "Swahili City-States",
     "start": 800, "end": 1500, "capital": "基尔瓦", "lon": 39.760, "lat": -8.950,
     "source": SRC_COMMON, "confidence": "medium", "note": "东非海岸诸城并立，本表取基尔瓦概位"},
    {"id": "africa-mali", "civ": "africa", "zh": "马里帝国", "orig": "Mali Empire",
     "start": 1235, "end": 1600, "capital": "尼亚尼", "lon": -10.500, "lat": 11.300,
     "source": SRC_COMMON, "confidence": "medium", "note": "松迪亚塔建国；曼丁哥人帝国"},
    {"id": "africa-songhai", "civ": "africa", "zh": "桑海帝国", "orig": "Songhai Empire",
     "start": 1340, "end": 1591, "capital": "加奥", "lon": 0.040, "lat": 16.270,
     "source": SRC_COMMON, "confidence": "medium", "note": "继马里而起的西非强权"},
    {"id": "africa-benin", "civ": "africa", "zh": "贝宁王国", "orig": "Kingdom of Benin",
     "start": 1440, "end": 1897, "capital": "贝宁城", "lon": 5.620, "lat": 6.340,
     "source": SRC_COMMON, "confidence": "medium", "note": "今尼日利亚南部，与贝宁共和国非同国"},
    {"id": "africa-zimbabwe", "civ": "africa", "zh": "大津巴布韦王国", "orig": "Great Zimbabwe",
     "start": 1100, "end": 1550, "capital": "大津巴布韦", "lon": 30.930, "lat": -20.270,
     "source": SRC_ARCH, "confidence": "medium", "note": "绍纳人石城共同体"},
    {"id": "africa-almoravid", "civ": "africa", "zh": "穆拉比特王朝", "orig": "Almoravid",
     "start": 1050, "end": 1147, "capital": "马拉喀什", "lon": -7.990, "lat": 31.630,
     "source": SRC_COMMON, "confidence": "medium", "note": "撒哈拉柏柏尔人，跨摩洛哥与西苏丹"},
    {"id": "africa-almohad", "civ": "africa", "zh": "穆瓦希德王朝", "orig": "Almohad",
     "start": 1121, "end": 1269, "capital": "马拉喀什", "lon": -7.990, "lat": 31.630,
     "source": SRC_COMMON, "confidence": "medium", "note": "取代穆拉比特，领马格里布与安达卢斯"},
    {"id": "africa-solomonic", "civ": "africa", "zh": "埃塞俄比亚所罗门王朝", "orig": "Solomonic Dynasty",
     "start": 1270, "end": 1974, "capital": "贡德尔", "lon": 37.470, "lat": 12.600,
     "source": SRC_COMMON, "confidence": "medium", "note": "17 世纪后都贡德尔；此前都城几经迁徙"},
]

# ---------------------------------------------------------------------------
# 事件种子：(year, date, place, lon, lat, title, detail, kind, confidence)
# civ 由分组决定；date 可空；detail ≤80 字。
# ---------------------------------------------------------------------------

EVENTS = []

def _ev(civ, rows):
    for r in rows:
        EVENTS.append({
            "year": r[0], "date": r[1], "civ": civ, "place": r[2],
            "lon": r[3], "lat": r[4], "title": r[5], "detail": r[6],
            "kind": r[7], "source": SRC_COMMON, "confidence": r[8],
        })

_ev("mesopotamia", [
    (-3500, None, "乌鲁克", 45.647, 31.033, "乌鲁克象形文字出现", "楔形文字前身的图画符号刻于泥板，为已知最早文字系统之一。", "tech", "medium"),
    (-3100, None, "乌鲁克", 45.647, 31.033, "乌鲁克扩张期", "城市面积扩大，泥板文书与陶印广泛使用，国家组织成形。", "polity", "medium"),
    (-2900, None, "基什", 44.650, 32.540, "早王朝诸城邦并立", "苏美尔城邦争霸，基什、乌鲁克、拉格什、乌尔相继称雄。", "polity", "medium"),
    (-2600, None, "拉格什", 46.580, 31.420, "拉格什王国兴起", "苏美尔南部强国，保留有大量铭文与灌溉工程记录。", "polity", "medium"),
    (-2334, None, "阿卡德", None, None, "萨尔贡建阿卡德帝国", "萨尔贡统一两河南部，首创跨城邦的集权帝国体制。", "polity", "medium"),
    (-2270, None, "阿卡德", None, None, "纳拉姆辛称神", "纳拉姆辛自号神，扩张至叙利亚山区，帝国达于极盛。", "polity", "medium"),
    (-2154, None, "阿卡德", None, None, "古提人入侵灭阿卡德", "东方山地部族古提人南下，阿卡德帝国崩解。", "migration", "low"),
    (-2112, None, "乌尔", 46.103, 30.964, "乌尔第三王朝建立", "乌尔纳姆统一苏美尔，颁布已知最早成文法典之一。", "polity", "high"),
    (-2100, None, "乌尔", 46.103, 30.964, "乌尔纳姆法典颁行", "条文刻于石碑，含罚金与婚姻、伤害赔偿规定。", "law", "high"),
    (-2004, None, "乌尔", 46.103, 30.964, "埃兰人陷乌尔", "埃兰军队攻破乌尔城，乌尔第三王朝灭亡。", "war", "medium"),
    (-1930, None, "拉尔萨", 45.850, 31.200, "拉尔萨崛起", "拉尔萨与伊辛分据两河南部，商业复苏。", "polity", "medium"),
    (-1894, None, "巴比伦", 44.424, 32.542, "古巴比伦王国建立", "阿摩利人首领苏穆阿布姆建城立国。", "polity", "high"),
    (-1792, None, "巴比伦", 44.424, 32.542, "汉谟拉比即位", "第六代王汉谟拉比在位期间统一两河南部。", "polity", "high"),
    (-1754, None, "巴比伦", 44.424, 32.542, "汉谟拉比法典颁行", "法典刻于玄武岩石柱，含诉讼、财产、婚姻与刑罚条文。", "law", "high"),
    (-1595, None, "巴比伦", 44.424, 32.542, "赫梯人灭古巴比伦", "赫梯军队自北方突入，巴比伦城陷落，古巴比伦终结。", "war", "medium"),
    (-1500, None, "米坦尼", None, None, "米坦尼王国称雄", "胡里特人结合战车队势力，控叙利亚北部与两河上游。", "polity", "medium"),
    (-1400, None, "阿淑尔", 43.260, 35.440, "中亚述王权巩固", "亚述据底格里斯中游，开始向外扩张。", "polity", "medium"),
    (-1300, None, "尼尼微", 43.150, 36.360, "中亚述扩张", "亚述兵锋至叙利亚，米坦尼解体。", "war", "medium"),
    (-1155, None, "巴比伦", 44.424, 32.542, "埃兰人陷巴比伦", "加喜特巴比伦末叶为埃兰所破。", "war", "medium"),
    (-911, None, "尼尼微", 43.150, 36.360, "新亚述帝国开端", "阿达德尼拉里二世振兴亚述，铁器军队横行近东。", "polity", "high"),
    (-883, None, "尼姆鲁德", 43.430, 36.100, "亚述新都宁姆鲁德", "阿淑尔纳西尔帕二世营建西北宫，浮雕记事繁盛。", "polity", "medium"),
    (-717, None, "杜尔舍鲁金", 43.150, 36.510, "萨尔贡二世建新都", "杜尔舍鲁金宫城落成，为亚述晚期都城之一。", "polity", "medium"),
    (-671, None, "尼尼微", 43.150, 36.360, "亚述征埃及", "埃萨尔哈东率军下尼罗河谷，一度占领孟菲斯。", "war", "medium"),
    (-626, None, "巴比伦", 44.424, 32.542, "新巴比伦建立", "那波帕拉萨尔据巴比伦独立，与米底结盟。", "polity", "high"),
    (-612, None, "尼尼微", 43.150, 36.360, "尼尼微陷落", "米底与新巴比伦联军破尼尼微，新亚述帝国灭亡。", "war", "high"),
    (-605, None, "卡尔基米什", 38.020, 36.880, "卡尔基米什战役", "新巴比伦击败埃及与亚述残部，控叙利亚。", "war", "medium"),
    (-587, None, "巴比伦", 44.424, 32.542, "巴比伦之囚", "尼布甲尼撒二世陷耶路撒冷，迁犹太居民至巴比伦。", "war", "medium"),
    (-539, None, "巴比伦", 44.424, 32.542, "波斯灭新巴比伦", "居鲁士二世兵不血刃入巴比伦，两河并入波斯帝国。", "war", "high"),
    (-312, None, "塞琉西亚", 44.400, 33.100, "塞琉古建塞琉西亚", "继业者塞琉古在底格里斯河畔营建都城。", "polity", "medium"),
    (-141, None, "泰西封", 44.580, 33.090, "帕提亚取两河", "安息人西进夺塞琉西亚，泰西封渐成新都。", "war", "medium"),
    (116, None, "泰西封", 44.580, 33.090, "罗马军陷泰西封", "图拉真远征两河，一度攻占帕提亚都城。", "war", "medium"),
    (224, None, "泰西封", 44.580, 33.090, "萨珊取代安息", "阿尔达希尔一世灭安息，两河归萨珊王朝。", "polity", "medium"),
    (637, None, "卡迪西亚", 45.100, 31.600, "卡迪西亚战役", "阿拉伯军败萨珊主力，两河门户洞开。", "war", "high"),
    (762, None, "巴格达", 44.361, 33.315, "巴格达建城", "曼苏尔营建圆城，阿拔斯王朝首都于此。", "polity", "high"),
    (1258, None, "巴格达", 44.361, 33.315, "蒙古陷巴格达", "旭烈兀西征军毁城，阿拔斯哈里发终结。", "war", "high"),
])

_ev("egypt", [
    (-4000, None, "希拉孔波利斯", 32.770, 25.090, "涅伽达文化扩张", "上埃及聚落整合，彩陶与权标头反映首领权力。", "tech", "medium"),
    (-3100, None, "阿拜多斯", 31.420, 26.180, "那尔迈统一上下埃及", "那尔迈调色板记上下埃及归一，早王朝开端。", "polity", "medium"),
    (-2686, None, "孟菲斯", 31.250, 29.867, "古王国开始", "第三王朝起，王权神化，石造陵墓渐兴。", "polity", "high"),
    (-2630, None, "萨卡拉", 31.210, 29.870, "左塞尔阶梯金字塔", "伊姆霍特普设计层级石塔，埃及石构建筑起点。", "tech", "medium"),
    (-2560, None, "吉萨", 31.130, 29.980, "大金字塔建成", "胡夫金字塔为古王国工程顶峰。", "tech", "high"),
    (-2181, None, "孟菲斯", 31.250, 29.867, "古王国崩解", "王权衰微，地方贵族割据，第一中间期开始。", "polity", "medium"),
    (-2055, None, "底比斯", 32.642, 25.700, "中王国统一", "门图霍特普二世重集上下埃及，中王国开端。", "polity", "medium"),
    (-1991, None, "法尤姆", 30.850, 29.400, "塞索斯特里斯二世垦田", "法尤姆绿洲水利开发，农业增产。", "tech", "medium"),
    (-1650, None, "阿瓦里斯", 31.821, 30.787, "喜克索斯人据三角洲", "外族入主下埃及，第二中间期开始。", "migration", "medium"),
    (-1550, None, "底比斯", 32.642, 25.700, "雅赫摩斯逐喜克索斯", "南底比斯王朝北伐复国，新王国开端。", "war", "high"),
    (-1479, None, "底比斯", 32.642, 25.700, "图特摩斯三世即位", "这位 warrior-king 扩张至叙利亚与努比亚。", "polity", "high"),
    (-1457, None, "美吉多", 35.300, 32.600, "美吉多战役", "图特摩斯三世击败叙利亚联军，巴勒斯坦归附。", "war", "medium"),
    (-1353, None, "阿马尔奈", 30.910, 27.280, "埃赫那吞宗教改革", "迁都阿马尔奈，推行太阳神阿吞崇拜。", "religion", "medium"),
    (-1279, None, "底比斯", 32.642, 25.700, "拉美西斯二世即位", "新王国后期盛君，营建阿布辛拜勒与拉美西斯城。", "polity", "high"),
    (-1274, None, "卡迭石", 36.500, 34.600, "卡迭石战役", "埃及与赫梯争叙利亚，战后缔和约。", "war", "high"),
    (-1259, None, "卡迭石", 36.500, 34.600, "埃赫和约", "埃及与赫梯缔结盟约，为传世最早国际和约之一。", "law", "medium"),
    (-1070, None, "塔尼斯", 31.900, 30.967, "新王国终结", "王权分裂，第三中间期开始。", "polity", "medium"),
    (-728, None, "纳帕塔", 31.850, 18.550, "库施王入埃及", "努比亚王朝北上，统治上埃及。", "war", "low"),
    (-664, None, "塞易斯", 30.770, 30.960, "舍易斯王朝", "普萨美提克一世重集埃及，晚后期开始。", "polity", "medium"),
    (-525, None, "佩鲁西姆", 32.550, 31.250, "波斯第一次征埃及", "冈比西斯二世败埃及，置波斯行省。", "war", "medium"),
    (-332, None, "亚历山大", 29.916, 31.202, "亚历山大入埃及", "马其顿军抵埃及，建亚历山大城。", "war", "high"),
    (-305, None, "亚历山大", 29.916, 31.202, "托勒密王朝建立", "托勒密一世据埃及，建缪斯宫与图书馆。", "polity", "high"),
    (-283, None, "亚历山大", 29.916, 31.202, "亚历山大图书馆兴盛", "托勒密王朝广藏手抄本，希腊学术中心于此。", "tech", "medium"),
    (-30, None, "亚历山大", 29.916, 31.202, "克娄巴特拉七世死", "亚克兴战败后女王自尽，埃及入罗马版图。", "war", "high"),
    (39, None, "亚历山大", 29.916, 31.202, "亚历山大里亚爆发暴动", "罗马统治期犹太人与希腊裔冲突记录。", "war", "low"),
    (641, None, "福斯塔特", 31.240, 30.000, "阿拉伯征服埃及", "阿慕尔·伊本·阿斯进军，埃及脱离拜占庭。", "war", "high"),
    (969, None, "开罗", 31.250, 30.063, "法蒂玛建开罗", "新城营建，爱资哈尔清真寺同期创立。", "polity", "high"),
    (972, None, "开罗", 31.250, 30.063, "爱资哈尔开学", "什叶派宗教学院渐成伊斯兰学术重镇。", "religion", "medium"),
    (1171, None, "开罗", 31.250, 30.063, "萨拉丁废法蒂玛", "阿尤布王朝取代法蒂玛，奉逊尼派。", "polity", "high"),
    (1250, None, "开罗", 31.250, 30.063, "马穆鲁克掌权", "奴隶军将领拥立苏丹，马穆鲁克王朝开端。", "polity", "high"),
    (1260, None, "艾因贾鲁特", 35.300, 32.500, "艾因贾鲁特战役", "马穆鲁克败蒙古西征军，阻其入非洲。", "war", "high"),
    (1517, None, "开罗", 31.250, 30.063, "奥斯曼征服埃及", "塞利姆一世并入埃及，马穆鲁克转为地方势力。", "war", "high"),
    (1798, None, "亚历山大", 29.916, 31.202, "拿破仑远征埃及", "法军登陆亚历山大，带来埃及学考察。", "war", "medium"),
    (1805, None, "开罗", 31.250, 30.063, "穆罕默德·阿里掌权", "阿尔巴尼亚裔军官自立帕夏，近代埃及改革开端。", "polity", "medium"),
])

_ev("anatolia", [
    (-1650, None, "哈图沙", 34.630, 40.020, "赫梯古王国建立", "哈图西里一世据哈图沙立国，安纳托利亚强权兴起。", "polity", "medium"),
    (-1590, None, "哈图沙", 34.630, 40.020, "赫梯编订成文法", "赫梯法典刻于泥板，含村落、借贷与伤害赔偿条款。", "law", "medium"),
    (-1500, None, "哈图沙", 34.630, 40.020, "赫梯新王国开端", "苏庇路里乌玛一世时代扩张至叙利亚北部。", "polity", "high"),
    (-1370, None, "哈图沙", 34.630, 40.020, "赫梯与叙利亚争霸", "赫梯涉入米坦尼遗产争夺，与埃及相持。", "war", "medium"),
    (-1274, None, "卡迭石", 36.500, 34.600, "卡迭石会战", "赫梯击退拉美西斯二世，叙里亚霸权僵持。", "war", "high"),
    (-1178, None, "哈图沙", 34.630, 40.020, "赫梯帝国崩解", "海上民族浪潮中哈图沙被毁，新赫梯诸邦分立。", "migration", "medium"),
    (-1100, None, "卡尔基米什", 38.020, 36.880, "新赫梯城邦延续", "叙利亚北部鲁汶人诸邦以象形文字铭刻传世。", "polity", "medium"),
    (-800, None, "戈尔迪翁", 30.620, 39.650, "弗里吉亚立国", "迈达斯王传说所系，安纳托利亚中部强国。", "polity", "medium"),
    (-695, None, "戈尔迪翁", 30.620, 39.650, "辛梅里安人入侵", "游牧部族南下，弗里吉亚都城陷落。", "migration", "low"),
    (-680, None, "萨迪斯", 28.030, 38.480, "吕底亚建国", "巨吉斯王朝起，据赫尔穆斯河谷。", "polity", "medium"),
    (-600, None, "萨迪斯", 28.030, 38.480, "铸行金银币", "吕底亚铸造成色统一的金银币，商路交换规范化。", "tech", "high"),
    (-546, None, "萨迪斯", 28.030, 38.480, "波斯灭吕底亚", "居鲁士二世攻陷萨迪斯，克罗伊斯被俘。", "war", "high"),
    (-277, None, "安卡拉", 32.860, 39.930, "加拉太人迁入", "高卢人渡海至小亚中部，建三部落联盟。", "migration", "medium"),
    (-281, None, "阿马西亚", 35.830, 40.650, "本都立国", "米特拉达梯一世据黑海南岸，王朝始立。", "polity", "medium"),
    (-88, None, "阿马西亚", 35.830, 40.650, "本都与罗马开战", "米特拉达梯六世东征罗马亚细亚行省。", "war", "medium"),
    (-62, None, "泽拉", 35.000, 40.300, "本都败于罗马", "庞培东征，本都王国沦为附庸。", "war", "medium"),
    (330, None, "君士坦丁堡", 28.980, 41.014, "君士坦丁堡定都", "君士坦丁大帝营建新都，拜占庭帝国核心形成。", "polity", "high"),
    (726, None, "君士坦丁堡", 28.980, 41.014, "毁坏圣像运动", "拜占庭皇帝下令拆毁圣像，政教争执延续百余年。", "religion", "medium"),
    (1071, None, "曼齐刻尔特", 38.770, 39.350, "曼齐刻尔特战役", "塞尔柱阿尔普阿尔斯兰俘拜占庭皇帝，小亚门户大开。", "war", "high"),
    (1077, None, "科尼亚", 32.490, 37.870, "罗姆苏丹国建立", "苏莱曼沙据安纳托利亚西部，建罗姆苏丹国。", "polity", "high"),
    (1198, None, "西斯", 35.580, 37.270, "奇里乞亚亚美尼亚称王", "莱翁二世加冕，沿海亚美尼亚王国正规化。", "polity", "medium"),
    (1204, None, "特拉布宗", 39.813, 40.869, "特拉布宗帝国分立", "十字军陷君堡后，科穆宁家族据黑海东岸立国。", "polity", "medium"),
    (1243, None, "科塞达格", 35.500, 39.800, "科塞达格战役", "蒙古拜住击败罗姆苏丹，小亚诸邦转附蒙古。", "war", "medium"),
    (1299, None, "瑟于特", 30.500, 39.400, "奥斯曼公国兴起", "奥斯曼一世据部落领地，后发展为跨洲帝国。", "polity", "high"),
    (1308, None, "科尼亚", 32.490, 37.870, "罗姆苏丹国终结", "塞尔柱宗主权瓦解，安纳托利亚诸贝伊国并立。", "polity", "medium"),
    (1375, None, "西斯", 35.580, 37.270, "奇里乞亚沦陷", "马穆鲁克军灭亚美尼亚王国，沿海归伊斯兰政权。", "war", "medium"),
    (1453, None, "君士坦丁堡", 28.980, 41.014, "君士坦丁堡陷落", "穆罕默德二世破城，拜占庭帝国灭亡。", "war", "high"),
    (1461, None, "特拉布宗", 39.813, 40.869, "特拉布宗并入奥斯曼", "末代遗国投降，黑海南岸归奥斯曼。", "war", "medium"),
    (1514, None, "恰尔迪兰", 44.100, 39.400, "恰尔迪兰战役", "奥斯曼塞利姆一世败萨法维波斯，东安纳托利亚定型。", "war", "medium"),
    (1683, None, "维也纳", 16.370, 48.210, "维也纳之围", "奥斯曼第二次围维也纳失败，帝国由盛转衰。", "war", "medium"),
])

_ev("greece", [
    (-2700, None, "克诺索斯", 25.163, 35.298, "米诺斯城市兴起", "克里特岛宫殿建筑群出现，海上贸易网络成形。", "polity", "medium"),
    (-1700, None, "克诺索斯", 25.163, 35.298, "米诺斯宫殿扩建", "新宫殿时期壁画与排水工程发达。", "tech", "medium"),
    (-1600, None, "迈锡尼", 22.756, 37.731, "迈锡尼文明兴起", "希腊 mainland 竖井墓与城堡文明成形。", "polity", "medium"),
    (-1450, None, "克诺索斯", 25.163, 35.298, "克里特转归迈锡尼", "阿卡亚人入主克诺索斯，线形文字乙入克里特。", "war", "low"),
    (-1250, None, "梯林斯", 22.800, 37.597, "迈锡尼城堡群鼎盛", "伯罗奔尼撒诸堡设防，特洛伊战争传说时代。", "polity", "low"),
    (-1100, None, "雅典", 23.728, 37.984, "青铜文明崩解", "迈锡尼诸城焚毁，希腊进入文字遗存稀少期。", "migration", "medium"),
    (-800, None, "雅典", 23.728, 37.984, "字母文字传入", "腓尼基字母改造为希腊字母，古风时代开启。", "tech", "medium"),
    (-776, None, "奥林匹亚", 21.630, 37.640, "首届奥林匹克运动会", "希腊城邦共同祭竞技会传统开端。", "religion", "medium"),
    (-734, None, "叙拉古", 15.287, 37.075, "希腊殖民叙拉古", "科林斯人在西西里建殖民城邦。", "migration", "medium"),
    (-594, None, "雅典", 23.728, 37.984, "梭伦改革", "梭伦立法废债务奴役，奠定雅典民主基础。", "law", "high"),
    (-508, None, "雅典", 23.728, 37.984, "克里斯提尼改革", "按地域部落重组公民，雅典民主体制确立。", "law", "high"),
    (-490, None, "马拉松", 23.970, 38.150, "马拉松战役", "雅典军败波斯远征军，希波战争第一阶段告捷。", "war", "high"),
    (-480, None, "温泉关", 22.540, 38.790, "温泉关阻击战", "斯巴达三百勇士断后，主力南撤。", "war", "high"),
    (-480, None, "萨拉米斯", 23.500, 37.950, "萨拉米斯海战", "希腊联军破波斯舰队，希波战争转折。", "war", "high"),
    (-478, None, "雅典", 23.728, 37.984, "提洛同盟成立", "爱琴海诸盟邦以雅典为首，抗波斯同盟制度化。", "polity", "medium"),
    (-431, None, "雅典", 23.728, 37.984, "伯罗奔尼撒战争爆发", "雅典与斯巴达两大同盟开战，希腊内战绵延二十七年。", "war", "high"),
    (-404, None, "雅典", 23.728, 37.984, "雅典投降斯巴达", "长墙拆毁，提洛同盟解散，斯巴达霸权临头。", "war", "medium"),
    (-371, None, "留克特拉", 22.380, 37.250, "留克特拉战役", "忒拜军败斯巴达，希腊霸权转入忒拜。", "war", "medium"),
    (-338, None, "喀罗尼亚", 22.980, 38.380, "喀罗尼亚战役", "腓力二世马其顿军败希腊联军，城邦时代终结。", "war", "high"),
    (-334, None, "格拉尼库斯", 27.600, 39.700, "亚历山大东渡", "马其顿军渡海峡入小亚，波斯帝国走向瓦解。", "war", "high"),
    (-333, None, "伊苏斯", 36.200, 36.850, "伊苏斯战役", "亚历山大败大流士三世，叙利亚地中海沿岸归马其顿。", "war", "high"),
    (-331, None, "高加米拉", 43.400, 35.500, "高加米拉战役", "马其顿军击溃波斯主力，波斯帝国覆灭。", "war", "high"),
    (-323, None, "巴比伦", 44.424, 32.542, "亚历山大去世", "大帝崩于巴比伦，继业者战争随即展开。", "polity", "high"),
    (-301, None, "伊普苏斯", 31.200, 38.300, "伊普苏斯战役", "继业者会战，安提柯阵亡，希腊化王国格局定型。", "war", "medium"),
    (-280, None, "雅典", 23.728, 37.984, "埃托利亚与亚该亚同盟", "中部与伯罗奔尼撒城邦结成防御同盟。", "polity", "low"),
    (-168, None, "皮德纳", 22.600, 40.380, "皮德纳战役", "罗马军团败马其顿，安提柯王朝灭亡。", "war", "medium"),
    (-146, None, "科林斯", 22.951, 37.940, "科林斯被毁", "罗马镇压亚该亚同盟，希腊并入罗马势力圈。", "war", "medium"),
    (88, None, "雅典", 23.728, 37.984, "雅典同盟反罗马", "希腊城邦联合对抗罗马总督，旋即失败。", "war", "low"),
    (395, None, "君士坦丁堡", 28.980, 41.014, "罗马分治", "狄奥多西一世死后东西分治，希腊世界归入东罗马。", "polity", "medium"),
    (1204, None, "君士坦丁堡", 28.980, 41.014, "第四次十字军东征", "十字军劫掠君堡，希腊地区转入法兰克领主统治。", "war", "medium"),
    (1456, None, "雅典", 23.728, 37.984, "奥斯曼据雅典", "雅典公国投降，希腊大部入奥斯曼版图。", "war", "medium"),
    (1830, None, "雅典", 23.728, 37.984, "希腊独立承认", "伦敦会议承立新希腊王国，奥斯曼统治告终。", "polity", "medium"),
])

_ev("rome", [
    (-753, None, "罗马", 12.670, 41.969, "传统建城纪年", "罗慕路斯建城传说，考古对应拉丁聚落早期层位。", "polity", "medium"),
    (-509, None, "罗马", 12.670, 41.969, "共和国建立", "驱逐末代王高傲者塔克文，执政官体制开端。", "polity", "high"),
    (-494, None, "罗马", 12.670, 41.969, "平民撤离运动", "平民退居圣山，逼设保民官，等级斗争推进。", "law", "medium"),
    (-450, None, "罗马", 12.670, 41.969, "十二铜表法颁行", "成文法刻于铜表公示，罗马私法起点。", "law", "high"),
    (-396, None, "维爱", 11.960, 42.000, "攻陷维爱", "罗马兼并伊特鲁里亚邻城，拉丁姆霸权确立。", "war", "medium"),
    (-264, None, "墨西拿", 15.550, 38.190, "第一次布匿战争爆发", "罗马与迦太基争西西里，地中海霸权开战。", "war", "high"),
    (-216, None, "坎尼", 17.160, 41.300, "坎尼会战", "汉尼拔围歼罗马军团，罗马最重挫败之一。", "war", "high"),
    (-202, None, "扎马", 9.280, 36.850, "扎马战役", "西庇阿败汉尼拔，第二次布匿战争告终。", "war", "high"),
    (-146, None, "迦太基", 10.320, 36.850, "迦太基毁灭", "第三次布匿战争结束，罗马焚城置阿非利加行省。", "war", "high"),
    (-133, None, "罗马", 12.670, 41.969, "提比略·格拉古改革", "土地法案触怒元老派，改革者被杀，共和危机起。", "law", "medium"),
    (-73, None, "维苏威", 14.430, 40.820, "斯巴达克起义", "角斗士奴隶起义席卷意大利，三年后被镇压。", "war", "medium"),
    (-60, None, "罗马", 12.670, 41.969, "前三头同盟", "凯撒、庞培、克拉苏私下分掌势力。", "polity", "medium"),
    (-49, None, "卢比孔河", 12.250, 44.050, "凯撒跨过卢比孔", "凯撒率军渡河进罗马，内战爆发。", "war", "high"),
    (-44, None, "罗马", 12.670, 41.969, "凯撒遇刺", "元老院共和派刺杀终身独裁官凯撒。", "war", "high"),
    (-31, None, "亚克兴", 20.750, 37.550, "亚克兴海战", "屋大维败安东尼与克娄巴特拉联军，帝国在望。", "war", "high"),
    (-27, None, "罗马", 12.670, 41.969, "元首制确立", "屋大维获奥古斯都号，罗马帝国开端。", "polity", "high"),
    (98, None, "罗马", 12.670, 41.969, "图拉真即位", "帝国版图扩张至最大规模的前期君主之一。", "polity", "medium"),
    (117, None, "罗马", 12.670, 41.969, "帝国疆域极盛", "图拉真死时版图西起不列颠东至两河。", "polity", "medium"),
    (212, None, "罗马", 12.670, 41.969, "卡拉卡拉敕令", "帝国境内自由民统一授罗马公民权。", "law", "medium"),
    (284, None, "米兰", 9.190, 45.464, "戴克里先改革", "君主制取代元首制，四头分治整顿帝国。", "polity", "medium"),
    (313, None, "米兰", 9.190, 45.464, "米兰敕令", "基督教合法化，帝国宗教政策转折。", "religion", "high"),
    (395, None, "米兰", 9.190, 45.464, "东西罗马分治", "狄奥多西死后帝国分与两子。", "polity", "high"),
    (410, None, "罗马", 12.670, 41.969, "西哥特陷罗马", "阿拉里克破城，震撼整个古典世界。", "war", "high"),
    (476, None, "拉文纳", 12.200, 44.417, "西罗马灭亡", "奥多亚克废罗慕路斯·奥古斯都路斯，传统纪年截止。", "polity", "high"),
    (493, None, "拉文纳", 12.200, 44.417, "东哥特王国建立", "狄奥多里克灭奥多亚克，据意大利。", "polity", "medium"),
    (553, None, "拉文纳", 12.200, 44.417, "拜占庭复国意大利", "查士丁尼大将贝利萨留、纳尔塞斯平定东哥特。", "war", "medium"),
    (568, None, "帕维亚", 9.160, 45.180, "伦巴第人入意", "阿尔博因率伦巴第人越阿尔卑斯，据北意。", "migration", "medium"),
    (754, None, "罗马", 12.670, 41.969, "教宗国奠基", "丕平献土，教宗领有拉文纳至罗马一带领地。", "polity", "high"),
    (800, None, "罗马", 12.670, 41.969, "查理曼加冕", "教宗利奥三世加冕法兰克王为罗马人的皇帝。", "polity", "high"),
    (1084, None, "罗马", 12.670, 41.969, "诺曼人劫罗马", "罗伯特·吉斯卡尔入城，教宗格列高利七世出逃。", "war", "low"),
    (1282, None, "巴勒莫", 13.360, 38.120, "西西里晚祷起义", "法王安茹统治被推翻，南意转入阿拉贡系。", "war", "medium"),
    (1347, None, "佛罗伦萨", 11.255, 43.770, "黑死病入意大利", "鼠疫沿商路蔓延，城邦人口锐减。", "migration", "medium"),
    (1508, None, "罗马", 12.670, 41.969, "康布雷同盟", "教宗、法兰西、神圣罗马帝国与西班牙结盟对威尼斯。", "war", "low"),
    (1861, None, "都灵", 7.690, 45.070, "意大利王国成立", "维托里奥·埃马努埃莱二世加冕，统一王国开端。", "polity", "high"),
    (1870, None, "罗马", 12.670, 41.969, "罗马并入王国", "法军撤离后意军取罗马，教宗国终结。", "war", "high"),
])

_ev("persia", [
    (-2700, None, "苏萨", 48.250, 32.190, "埃兰城邦兴起", "扎格罗斯西南铜石并用聚落转为城邑。", "polity", "medium"),
    (-1150, None, "苏萨", 48.250, 32.190, "埃兰远征两河", "埃兰人袭巴比伦，掠走马尔杜克神像。", "war", "low"),
    (-728, None, "埃克巴坦那", 48.310, 34.800, "米底立国", "伊朗高原西北部各部族联合建王国。", "polity", "medium"),
    (-612, None, "尼尼微", 43.150, 36.360, "米底破尼尼微", "米底与新巴比伦联军灭亚述。", "war", "medium"),
    (-550, None, "帕萨尔加德", 53.180, 30.200, "居鲁士建波斯帝国", "波斯人居鲁士二世叛米底，阿契美尼德王朝开端。", "polity", "high"),
    (-539, None, "巴比伦", 44.424, 32.542, "居鲁士取巴比伦", "新巴比伦不战而降，犹太人获准返乡。", "war", "high"),
    (-522, None, "波斯波利斯", 52.890, 29.930, "大流士一世整顿", "分行省、定贡赋、修御道，帝国行政体系成型。", "polity", "high"),
    (-513, None, "博斯普鲁斯", 29.000, 41.100, "大流士征斯基泰", "波斯渡海峡入黑海北岸，受挫于草原游击。", "war", "low"),
    (-490, None, "马拉松", 23.970, 38.150, "波斯第一次侵希腊", "大流士远征军败于雅典。", "war", "high"),
    (-480, None, "温泉关", 22.540, 38.790, "第二次侵希腊", "薛西斯一世占雅典，海战旋败。", "war", "high"),
    (-330, None, "波斯波利斯", 52.890, 29.930, "波斯波利斯陷落", "亚历山大焚波斯都城，阿契美尼德终结。", "war", "high"),
    (-312, None, "苏萨", 48.250, 32.190, "塞琉古据波斯", "继业者塞琉古接管亚洲领地。", "polity", "medium"),
    (-247, None, "雷伊", 51.440, 35.600, "帕提亚独立", "阿尔沙克一世叛塞琉古，安息王朝开端。", "polity", "high"),
    (-129, None, "米底", 48.300, 34.000, "安息东拒塞琉古", "米特里达梯二世扩至两河，与罗马接壤。", "war", "medium"),
    (-53, None, "卡莱", 38.000, 35.100, "卡莱战役", "安息骑射全歼克拉苏罗马军，东线定型。", "war", "high"),
    (116, None, "泰西封", 44.580, 33.090, "图拉真占泰西封", "罗马短暂置亚美尼亚、亚述行省。", "war", "medium"),
    (224, None, "泰西封", 44.580, 33.090, "萨珊取代安息", "阿尔达希尔一世灭安息，复兴波斯王权。", "polity", "high"),
    (260, None, "埃德萨", 38.780, 37.150, "埃德萨俘罗马帝", "沙普尔一世俘瓦勒良皇帝，罗马东线震动。", "war", "medium"),
    (330, None, "泰西封", 44.580, 33.090, "摩尼教传播", "摩尼综合波斯宗教与基督教思想成教团。", "religion", "medium"),
    (651, None, "梅尔夫", 62.190, 37.660, "萨珊灭亡", "叶兹德格德三世死于木鹿，波斯入哈里发版图。", "war", "high"),
    (821, None, "梅尔夫", 62.190, 37.660, "塔希尔王朝建立", "波斯人地方王朝自治，阿拔斯哈里发仅宗主权。", "polity", "medium"),
    (867, None, "扎兰季", 61.870, 31.030, "萨法尔兴起", "雅库布·伊本·莱伊斯据锡斯坦，东进波斯。", "polity", "medium"),
    (874, None, "布哈拉", 64.429, 39.770, "萨曼王朝建立", "波斯文化复兴，布哈拉为学术都城。", "polity", "high"),
    (934, None, "雷伊", 51.440, 35.600, "白益王朝入主", "德莱木人部族南下，控巴格达哈里发。", "polity", "medium"),
    (977, None, "加兹尼", 68.330, 33.550, "加兹尼王朝建立", "突厥裔阿尔普特勤据阿富汗，频征印度。", "polity", "medium"),
    (1037, None, "伊斯法罕", 51.670, 32.650, "塞尔柱帝国建立", "图格鲁勒贝伊入波斯，逊尼派大国兴起。", "polity", "high"),
    (1071, None, "曼齐刻尔特", 38.770, 39.350, "塞尔柱败拜占庭", "阿尔普阿尔斯兰俘罗马努斯四世。", "war", "high"),
    (1194, None, "雷伊", 51.440, 35.600, "塞尔柱波斯终结", "花剌子模与西辽夹击，塞尔柱宗主权瓦解。", "war", "medium"),
    (1256, None, "大不里士", 46.290, 38.080, "伊尔汗国建立", "旭烈兀封地立国，波斯入蒙古治下。", "polity", "high"),
    (1335, None, "大不里士", 46.290, 38.080, "伊尔汗国崩解", "不赛因死后诸王建分立，波斯再度分裂。", "polity", "medium"),
    (1370, None, "撒马尔罕", 66.960, 39.650, "帖木儿帝国建立", "帖木儿据中亚，征伐两河与印度。", "polity", "high"),
    (1501, None, "伊斯法罕", 51.670, 32.650, "萨法维王朝建立", "伊斯玛仪一世据大不里士，定什叶派国教。", "polity", "high"),
    (1598, None, "伊斯法罕", 51.670, 32.650, "阿拔斯一世迁都", "阿拔斯大帝营建伊斯法罕，帝国中兴。", "polity", "medium"),
    (1789, None, "德黑兰", 51.420, 35.690, "卡扎尔王朝建立", "阿迦·穆罕默德汗统一波斯，定都德黑兰。", "polity", "medium"),
])

_ev("central_asia", [
    (-2200, None, "梅尔夫", 62.190, 37.660, "阿姆河绿洲文化成形", "马尔吉阿纳绿洲聚落与灌溉系统出现。", "tech", "low"),
    (-700, None, "片治肯特", 68.310, 39.480, "粟特城邦兴起", "泽拉夫善河谷诸城成为东西商路枢纽。", "polity", "medium"),
    (-200, None, "巴尔赫", 67.100, 36.750, "月氏西迁", "敦煌祁连间月氏为匈奴所逐，西迁阿姆河流域。", "migration", "low"),
    (-130, None, "费尔干纳", 71.780, 40.380, "大宛汗马之战", "李广利远征大宛，汉朝势力及于中亚西境。", "war", "low"),
    (30, None, "白沙瓦", 71.580, 34.020, "贵霜建国", "丘就却统一翕侯，贵霜帝国开端。", "polity", "high"),
    (78, None, "白沙瓦", 71.580, 34.020, "迦腻色迦护法", "贵霜王赞助佛教，犍陀罗艺术兴盛。", "religion", "medium"),
    (375, None, "巴尔赫", 67.100, 36.750, "贵霜衰散", "萨珊与游牧夹击，贵霜残余退居地方。", "war", "low"),
    (440, None, "巴尔赫", 67.100, 36.750, "嚈哒兴起", "白匈奴据阿姆河以南，与波斯、笈多争雄。", "polity", "medium"),
    (552, None, "哈拉和林", 102.837, 47.192, "突厥汗国建立", "阿史那部叛柔然，突厥汗国据漠北。", "polity", "medium"),
    (583, None, "哈拉和林", 102.837, 47.192, "东西突厥分汗", "汗国分裂为东西两牙，中亚归西突厥。", "polity", "medium"),
    (630, None, "塔尔巴哈台", 83.000, 46.500, "唐灭东突厥", "李靖、李世勣北破突厥，漠南置都督府。", "war", "low"),
    (657, None, "碎叶", 75.300, 42.800, "唐灭西突厥", "苏定方西征擒沙钵罗可汗，中亚置安西都护府。", "war", "medium"),
    (744, None, "哈拉和林", 102.837, 47.192, "回鹘汗国建立", "骨力裴罗联合回纥诸部，逐后突厥。", "polity", "medium"),
    (751, None, "怛罗斯", 72.240, 42.520, "怛罗斯之战", "阿拉伯联军败唐军，中亚伊斯兰化加速。", "war", "high"),
    (840, None, "哈拉和林", 102.837, 47.192, "回鹘汗国崩解", "黠戛斯南下破牙帐，回鹘西迁河西与西域。", "migration", "medium"),
    (840, None, "巴拉沙衮", 75.300, 42.750, "喀喇汗国建立", "突厥语部族据七河地区，东西两汗分治。", "polity", "medium"),
    (999, None, "布哈拉", 64.429, 39.770, "萨曼王朝终结", "喀喇汗与伽兹尼瓜分萨曼领土。", "war", "medium"),
    (1077, None, "玉龙杰赤", 61.830, 41.500, "花剌子模独立", "突厥总督脱离塞尔柱，据阿姆河下游。", "polity", "medium"),
    (1141, None, "卡特万", 71.500, 41.800, "卡特万战役", "西辽耶律大石败塞尔柱与花剌子模联军。", "war", "medium"),
    (1219, None, "玉龙杰赤", 61.830, 41.500, "蒙古征花剌子模", "成吉思汗西征，中亚诸城残破。", "war", "high"),
    (1222, None, "阿力麻里", 80.310, 44.000, "察合台汗国分封", "成吉思汗次子察合台得中亚封地。", "polity", "medium"),
    (1370, None, "撒马尔罕", 66.960, 39.650, "帖木儿立国", "帖木儿灭西察合台，都撒马尔罕。", "polity", "high"),
    (1500, None, "布哈拉", 64.429, 39.770, "昔班尼南下", "乌兹别克游牧部据河中，建布哈拉汗国。", "polity", "medium"),
    (1511, None, "希瓦", 60.360, 41.380, "希瓦汗国建立", "霍尔术兹汗据花剌子模绿洲独立。", "polity", "medium"),
    (1634, None, "伊犁", 81.320, 43.910, "准噶尔汗国兴起", "卫拉特四部联盟据天山北路。", "polity", "medium"),
    (1709, None, "浩罕", 70.930, 40.530, "浩罕汗国建立", "乌兹别克明格部据费尔干纳盆地独立。", "polity", "medium"),
    (1757, None, "伊犁", 81.320, 43.910, "准噶尔平定", "清朝西征灭准噶尔，天山北路入版图。", "war", "medium"),
    (1865, None, "塔什干", 69.240, 41.300, "沙俄取塔什干", "突厥斯坦总督区建立，中亚渐入俄属。", "war", "medium"),
    (1876, None, "浩罕", 70.930, 40.530, "浩罕汗国被废", "沙俄吞并费尔干纳，浩罕末代汗流放。", "war", "medium"),
    (1920, None, "希瓦", 60.360, 41.380, "希瓦汗国终结", "红军推翻希瓦汗，改设花剌子模人民共和国。", "war", "low"),
])

_ev("india", [
    (-3300, None, "摩亨佐-达罗", 68.140, 27.330, "印度河城市兴起", "规划街道、排水与印章文字的青铜文明成形。", "tech", "medium"),
    (-2600, None, "哈拉帕", 72.870, 30.630, "哈拉帕城市鼎盛", "印度河双城与村镇网络覆盖西北印巴。", "polity", "medium"),
    (-1500, None, "旁遮普", 74.000, 31.000, "吠陀文化开端", "雅利安部族入次大陆，梵诵《梨俱吠陀》成编。", "religion", "medium"),
    (-1200, None, "象城", None, None, "俱卢部族邦国", "恒河上游部族联盟，史诗时代背景。", "polity", "low"),
    (-800, None, "恒河中游", 82.000, 26.000, "恒河城市国家兴起", "聚落转为城邦，婆罗门教祭祀体系定型。", "polity", "low"),
    (-544, None, "王舍城", 85.420, 25.030, "诃黎央卡王朝建立", "频毗娑罗据摩揭陀，北印强权萌芽。", "polity", "medium"),
    (-528, None, "蓝毗尼", 83.270, 27.470, "释迦牟尼诞生", "佛教创始人诞生于迦毗罗卫附近。", "religion", "high"),
    (-483, None, "拘尸那揭罗", 83.900, 26.730, "佛陀涅槃", "释迦牟尼入涅槃，僧团分立传承。", "religion", "medium"),
    (-413, None, "华氏城", 85.140, 25.600, "湿术那伽王朝建立", "贵族政变取代诃黎央卡一系。", "polity", "medium"),
    (-345, None, "华氏城", 85.140, 25.600, "难陀王朝建立", "摩诃帕德摩·难陀兼并诸邦，国库充盈。", "polity", "medium"),
    (-322, None, "华氏城", 85.140, 25.600, "孔雀王朝建立", "旃陀罗笈多逐希腊驻军，统一北印。", "polity", "high"),
    (-305, None, "旁遮普", 74.000, 31.000, "抗塞琉古入侵", "旃陀罗笈多击败塞琉古一世，换得西北领地。", "war", "medium"),
    (-268, None, "华氏城", 85.140, 25.600, "阿育王即位", "孔雀王朝极盛，后皈依佛教。", "polity", "high"),
    (-261, None, "羯陵伽", 85.800, 19.400, "羯陵伽战争", "阿育王征服东海岸，战后弃武弘法。", "war", "high"),
    (-250, None, "鹿野苑", 83.000, 25.000, "阿育王立法敕石柱", "石刻诏书宣教正法，佛教外传斯里兰卡。", "religion", "medium"),
    (-185, None, "华氏城", 85.140, 25.600, "巽伽王朝建立", "普西亚米特拉弑孔雀末帝，印度教复兴。", "polity", "medium"),
    (-30, None, "阿玛拉瓦蒂", 80.360, 16.580, "萨塔瓦哈纳兴起", "德干高原政权控东西海岸商路。", "polity", "medium"),
    (78, None, "马图拉", 77.680, 27.500, "贵霜与笈多之间", "西北印诸族并立，犍陀罗与马图拉艺术并行。", "religion", "low"),
    (320, None, "华氏城", 85.140, 25.600, "笈多王朝建立", "旃陀罗笈多一世统一恒河中下游。", "polity", "high"),
    (380, None, "华氏城", 85.140, 25.600, "旃陀罗笈多二世盛世", "超日王时代梵语文学与数学繁荣。", "polity", "high"),
    (499, None, "乌贾因", 75.780, 23.180, "阿耶波多著书", "数学家阿耶波多提出圆周率与日地关系。", "tech", "medium"),
    (550, None, "华氏城", 85.140, 25.600, "笈多王朝崩解", "匈奴入侵与地方割据，北印再度分裂。", "war", "medium"),
    (606, None, "曲女城", 79.980, 26.890, "戒日王统一北印", "伐弹那王朝据曲女城，与玄奘相会。", "polity", "medium"),
    (647, None, "曲女城", 79.980, 26.890, "戒日王死后分裂", "帝国无嗣，地方王公并立。", "polity", "medium"),
    (750, None, "毗诃罗普尔", 90.420, 23.990, "波罗王朝建立", "孟加拉佛教王朝，庇护那烂陀寺。", "polity", "medium"),
    (753, None, "埃洛拉", 75.000, 20.020, "拉什特拉库塔兴起", "德干强权与波罗、普拉提哈拉三分北印。", "polity", "medium"),
    (848, None, "坦贾武尔", 79.140, 10.790, "朱罗王朝建立", "南印泰米尔强权，海军经营孟加拉湾。", "polity", "high"),
    (1017, None, "斯里兰卡", 80.700, 7.300, "朱罗征兰卡", "罗阇罗阇一世跨海征斯里兰卡。", "war", "medium"),
    (1206, None, "德里", 77.210, 28.610, "德里苏丹国开端", "库特卜-乌德-丁·艾巴克建奴隶王朝。", "polity", "high"),
    (1336, None, "亨比", 76.470, 15.330, "维查耶纳伽尔建国", "诃毗罗与布卡抗拒德里苏丹，据南印。", "polity", "high"),
    (1340, None, "德里", 77.210, 28.610, "图格鲁克王朝", "穆罕默德·宾·图格鲁克迁都德干旋返。", "polity", "medium"),
    (1438, None, "亨比", 76.470, 15.330, "维查耶纳伽尔极盛", "德瓦拉亚二世时代南印贸易与建筑繁荣。", "polity", "medium"),
    (1526, None, "帕尼帕特", 76.970, 29.390, "第一次帕尼帕特战役", "巴布尔败德里苏丹易卜拉欣·洛迪，莫卧儿开端。", "war", "high"),
    (1556, None, "帕尼帕特", 76.970, 29.390, "第二次帕尼帕特战役", "阿克巴击败苏尔王朝残余，巩固北印。", "war", "high"),
    (1674, None, "浦那", 73.860, 18.520, "马拉塔帝国建立", "希瓦吉加冕为马拉塔王，反莫卧儿割据。", "polity", "medium"),
    (1761, None, "帕尼帕特", 76.970, 29.390, "第三次帕尼帕特战役", "阿富汗杜兰尼败马拉塔，北印势力真空。", "war", "medium"),
    (1818, None, "浦那", 73.860, 18.520, "马拉塔战争结束", "英国东印度公司兼并马拉塔领地。", "war", "medium"),
])

_ev("east_asia", [
    (-2070, None, "二里头", 112.700, 34.620, "夏朝建立", "传统纪年禹传子启，世袭王朝开端；考古对应二里头文化。", "polity", "medium"),
    (-1600, None, "偃师", 112.780, 34.730, "商汤灭夏", "鸣条之战后商汤建商朝，都于亳。", "war", "medium"),
    (-1300, None, "安阳", 114.390, 36.100, "盘庚迁殷", "商朝后期定都殷墟，甲骨文成熟。", "polity", "high"),
    (-1046, None, "牧野", 113.500, 35.300, "武王伐纣", "牧野之战商军倒戈，周朝取代商朝。", "war", "high"),
    (-841, None, "镐京", 108.940, 34.340, "国人暴动", "周厉王出逃，共和行政，中国历史纪年自此连续。", "polity", "high"),
    (-770, None, "洛邑", 112.450, 34.620, "平王东迁", "犬戎破镐京，周室东迁洛邑，春秋开端。", "migration", "high"),
    (-722, None, "曲阜", 116.990, 35.580, "《春秋》纪年始", "鲁国史书记事起于隐公元年。", "law", "medium"),
    (-685, None, "临淄", 118.370, 36.670, "齐桓公称霸", "管仲辅齐，尊王攘夷为春秋首霸。", "polity", "medium"),
    (-551, None, "曲阜", 116.990, 35.580, "孔子诞生", "儒家创始人生于鲁国陬邑。", "religion", "high"),
    (-475, None, "洛阳", 112.450, 34.620, "战国开端", "诸侯兼并转入变法图强阶段。", "polity", "medium"),
    (-356, None, "咸阳", 108.710, 34.360, "商鞅变法", "秦国颁行垦田、军功与县制法令。", "law", "high"),
    (-221, None, "咸阳", 108.710, 34.360, "秦统一六国", "秦王政称始皇帝，郡县制推行全国。", "polity", "high"),
    (-214, None, "河套", 108.000, 41.000, "蒙恬北筑长城", "秦逐匈奴，连缀战国旧城为万里长城。", "tech", "medium"),
    (-209, None, "大泽乡", 117.100, 33.600, "陈胜吴广起义", "秦末民变爆发，六国旧贵族复国。", "war", "high"),
    (-202, None, "长安", 108.940, 34.340, "西汉建立", "刘邦称帝，定都长安。", "polity", "high"),
    (-138, None, "长安", 108.940, 34.340, "张骞出使西域", "凿空之行开通丝绸之路。", "migration", "high"),
    (-119, None, "漠北", 100.000, 45.000, "漠北之战", "卫青、霍去病大败匈奴主力。", "war", "medium"),
    (9, None, "长安", 108.940, 34.340, "王莽建新朝", "外戚王莽代汉，托古改制。", "polity", "medium"),
    (25, None, "洛阳", 112.450, 34.620, "东汉建立", "刘秀称帝，定都洛阳。", "polity", "high"),
    (105, None, "洛阳", 112.450, 34.620, "蔡伦改进造纸", "树皮麻头造纸工艺成熟推广。", "tech", "high"),
    (200, None, "官渡", 114.350, 35.630, "官渡之战", "曹操败袁绍，统一北方奠基。", "war", "high"),
    (208, None, "赤壁", 114.330, 29.710, "赤壁之战", "孙刘联军败曹操，三国鼎立成形。", "war", "high"),
    (220, None, "洛阳", 112.450, 34.620, "曹魏代汉", "曹丕称帝，东汉终结。", "polity", "high"),
    (266, None, "洛阳", 112.450, 34.620, "西晋建立", "司马炎代魏，后灭吴统一。", "polity", "medium"),
    (317, None, "建康", 118.780, 32.060, "东晋南渡", "永嘉之乱后司马睿镇建康，衣冠南渡。", "migration", "medium"),
    (420, None, "建康", 118.780, 32.060, "刘宋代晋", "刘裕称帝，南朝开端。", "polity", "medium"),
    (494, None, "洛阳", 112.450, 34.620, "北魏孝文帝迁都", "鲜卑汉化改革深入，改姓易服。", "polity", "medium"),
    (581, None, "长安", 108.940, 34.340, "隋朝建立", "杨坚代北周，后灭陈统一。", "polity", "high"),
    (605, None, "洛阳", 112.450, 34.620, "开凿大运河", "炀帝征发民力贯通南北漕渠。", "tech", "medium"),
    (618, None, "长安", 108.940, 34.340, "唐朝建立", "李渊称帝，定都长安。", "polity", "high"),
    (627, None, "长安", 108.940, 34.340, "贞观之治", "李世民即位，吏治清明，四夷宾服。", "polity", "high"),
    (645, None, "长安", 108.940, 34.340, "玄奘归国", "西行求法返长安，译经弘法。", "religion", "medium"),
    (755, None, "范阳", 115.980, 39.480, "安史之乱爆发", "安禄山起兵范阳，唐朝由盛转衰。", "war", "high"),
    (907, None, "开封", 114.350, 34.800, "五代开端", "朱温代唐，中原五代相继，十国并立。", "polity", "medium"),
    (960, None, "开封", 114.350, 34.800, "北宋建立", "赵匡胤陈桥兵变，黄袍加身。", "polity", "high"),
    (1004, None, "澶州", 115.300, 36.000, "澶渊之盟", "宋辽缔和约，百年北境相对安定。", "law", "medium"),
    (1127, None, "开封", 114.350, 34.800, "靖康之变", "金兵破开封，北宋终结，南宋南迁。", "war", "high"),
    (1271, None, "大都", 116.400, 39.900, "定国号元", "忽必烈采汉法建元朝。", "polity", "high"),
    (1279, None, "崖山", 113.550, 21.400, "崖山海战", "南宋残部覆灭，元朝统一全国。", "war", "high"),
    (1368, None, "南京", 118.780, 32.060, "明朝建立", "朱元璋称帝，北伐逐元。", "polity", "high"),
    (1405, None, "苏州", 120.620, 31.300, "郑和首下西洋", "宝船队远航印度洋，远达东非海岸。", "migration", "high"),
    (1421, None, "北京", 116.400, 39.900, "迁都北京", "明成祖正式以北京为京师。", "polity", "medium"),
    (1636, None, "沈阳", 123.430, 41.800, "后金改清", "皇太极在盛京称帝，定国号大清。", "polity", "high"),
    (1644, None, "北京", 116.400, 39.900, "清军入关", "李自成破北京后清军入关，定鼎中原。", "war", "high"),
    (300, None, "大阪", 135.500, 34.690, "大和王权成形", "古坟时代豪族联盟统一畿内。", "polity", "medium"),
    (645, None, "奈良", 135.800, 34.690, "大化改新", "孝德天皇仿唐制改革，中央集权。", "law", "medium"),
    (794, None, "京都", 135.768, 35.012, "平安京定都", "桓武天皇迁京都，平安时代开端。", "polity", "high"),
    (1185, None, "镰仓", 139.550, 35.320, "镰仓幕府建立", "源赖朝开府，武士政权开端。", "polity", "medium"),
    (1603, None, "东京", 139.692, 35.689, "江户幕府开幕", "德川家康受封征夷大将军，开幕府。", "polity", "high"),
    (918, None, "开城", 126.550, 37.970, "高丽王朝建立", "王建统一半岛中南部，定都开城。", "polity", "high"),
    (1392, None, "首尔", 126.980, 37.570, "朝鲜王朝建立", "李成桂废高丽，建朝鲜王朝。", "polity", "high"),
])

_ev("se_asia", [
    (-50, None, "波罗勉", 115.300, 11.800, "扶南立国", "中国史籍所载中南半岛早期王国。", "polity", "low"),
    (192, None, "美山", 108.100, 15.700, "占婆建国", "林邑立国于越南中部沿海。", "polity", "medium"),
    (550, None, "伊奢那城", 105.000, 12.500, "真腊兼并扶南", "扶南属国独立，渐成高棉前身。", "war", "low"),
    (650, None, "巨港", 104.750, -2.990, "室利佛逝兴起", "苏门答腊海上王国控马六甲海峡贸易。", "polity", "medium"),
    (802, None, "吴哥", 103.870, 13.410, "吴哥王朝开端", "阇耶跋摩二世登神王位，高棉帝国成形。", "polity", "high"),
    (849, None, "蒲甘", 94.860, 21.170, "蒲甘王朝建立", "缅甸半岛统一王朝开端。", "polity", "high"),
    (968, None, "河内", 105.850, 21.030, "大越国建立", "丁部领平十二使君，建大瞿越。", "polity", "high"),
    (1010, None, "河内", 105.850, 21.030, "李朝升龙建都", "李公蕴迁都升龙，越南儒学与佛教发展。", "polity", "medium"),
    (1113, None, "吴哥", 103.870, 13.410, "吴哥寺营建", "苏利耶跋摩二世建国寺，高棉建筑顶峰。", "tech", "medium"),
    (1238, None, "素可泰", 99.700, 17.020, "素可泰独立", "泰人诸邦脱离吴哥，建首个泰人王国。", "polity", "medium"),
    (1287, None, "蒲甘", 94.860, 21.170, "蒲甘亡于蒙古", "元军南下，缅甸分裂为诸邦。", "war", "medium"),
    (1293, None, "特鲁武兰", 112.420, -7.530, "满者伯夷建立", "罗登·韦查耶据爪哇东部立国。", "polity", "medium"),
    (1350, None, "阿瑜陀耶", 100.570, 14.350, "阿瑜陀耶王朝建立", "乌通王据湄南河下游，泰人强权兴起。", "polity", "high"),
    (1353, None, "琅勃拉邦", 102.136, 19.890, "澜沧王国建立", "法昂统一老挝诸部，建澜沧。", "polity", "medium"),
    (1431, None, "吴哥", 103.870, 13.410, "吴哥都城陷落", "阿瑜陀耶攻陷吴哥，高棉帝国衰落。", "war", "high"),
    (1434, None, "金边", 104.920, 11.560, "高棉迁都金边", "战后王室东迁，吴哥故都渐荒。", "polity", "medium"),
    (1511, None, "马六甲", 102.250, 2.200, "葡萄牙据马六甲", "阿尔布克尔克陷港，海峡贸易易手。", "war", "medium"),
    (1531, None, "勃固", 96.480, 17.320, "东吁王朝兴起", "莽瑞体统一缅甸中部，扩张沿海。", "polity", "medium"),
    (1527, None, "特鲁武兰", 112.420, -7.530, "满者伯夷终结", "爪哇诸邦与淡目苏丹国瓜分其地。", "war", "low"),
    (1551, None, "勃固", 96.480, 17.320, "白象王缅甸扩张", "莽应龙取阿瑜陀耶，缅甸势力达中南半岛大部。", "war", "medium"),
    (1707, None, "琅勃拉邦", 102.136, 19.890, "澜沧分裂", "王国裂为琅勃拉邦、万象、占巴塞三部。", "polity", "medium"),
    (1752, None, "曼德勒", 96.080, 21.980, "贡榜王朝建立", "雍籍牙复国，缅甸最后王朝开端。", "polity", "medium"),
    (1767, None, "阿瑜陀耶", 100.570, 14.350, "阿瑜陀耶陷落", "缅甸军焚城，暹罗复国后迁都曼谷。", "war", "high"),
    (1772, None, "曼谷", 100.500, 13.760, "曼谷王朝奠基", "郑信、却克里相继复国，暹罗重心南移。", "polity", "low"),
    (1802, None, "顺化", 107.590, 16.460, "阮朝统一越南", "嘉隆帝定都顺化，大越改称越南。", "polity", "medium"),
    (1832, None, "美山", 108.100, 15.700, "占婆最终并入越南", "末代占婆领地被阮朝兼并。", "war", "medium"),
    (1885, None, "曼德勒", 96.080, 21.980, "贡榜王朝终结", "第三次英缅战争后缅甸归英属印度。", "war", "medium"),
])

_ev("america", [
    (-2600, None, "卡拉尔", -77.520, -10.890, "小北城市营建", "秘鲁海岸最早的金字塔广场与聚落成形。", "polity", "medium"),
    (-1600, None, "拉文塔", -93.620, 18.180, "奥尔梅克兴起", "墨西哥湾沿岸巨像祭祀文化出现。", "polity", "medium"),
    (-1200, None, "圣洛伦索", -98.620, 17.450, "奥尔梅克首城", "圣洛伦索为中美洲母文化中心。", "polity", "low"),
    (-900, None, "查文", -77.190, -9.590, "查文文化形成", "安第斯山地宗教崇拜与石造神庙扩散。", "religion", "medium"),
    (-700, None, "蒙特阿尔班", -96.770, 17.050, "萨波特克建山城", "瓦哈卡河谷山顶城邦规划成形。", "polity", "medium"),
    (-400, None, "拉文塔", -93.620, 18.180, "奥尔梅克衰落", "祭祀中心废弃，文化影响传诸后继文明。", "polity", "low"),
    (-200, None, "查文", -77.190, -9.590, "查文文化终结", "山地神庙荒废，安第斯转入区域文化。", "polity", "low"),
    (-100, None, "纳斯卡", -75.010, -14.840, "纳斯卡地画开凿", "南部海岸坡面线条与几何地画成组出现。", "tech", "medium"),
    (100, None, "莫切", -80.030, -8.170, "莫切文化鼎盛", "北部河谷灌溉农业与陶俑工艺发达。", "polity", "medium"),
    (200, None, "特奥蒂瓦坎", -98.840, 19.690, "特奥蒂瓦坎建城", "日月金字塔与网格城市兴起。", "polity", "medium"),
    (300, None, "蒂瓦纳库", -68.670, -16.550, "高原文明成形", "的的喀喀湖南岸石构城邦发展。", "polity", "medium"),
    (600, None, "瓦里", -73.630, -13.620, "瓦里帝国扩张", "秘鲁中部山地政权向海岸与高地辐射。", "polity", "medium"),
    (600, None, "蒂卡尔", -89.630, 17.220, "玛雅古典期鼎盛", "蒂卡尔与卡拉克穆尔争霸，石碑纪年繁盛。", "polity", "high"),
    (700, None, "特奥蒂瓦坎", -98.840, 19.690, "特奥蒂瓦坎焚毁", "中墨西哥巨城遭火毁，人口外散。", "war", "medium"),
    (800, None, "莫切", -80.030, -8.170, "莫切文化终结", "干旱与洪水交替，北部海岸聚落废弃。", "polity", "low"),
    (900, None, "图拉", -99.340, 20.050, "托尔特克立国", "后古典期墨西哥中部强权兴起。", "polity", "medium"),
    (900, None, "卡霍基亚", -90.060, 38.570, "密西西比文化兴盛", "北美东部土墩社群与贸易网扩大。", "polity", "medium"),
    (900, None, "蒂卡尔", -89.630, 17.220, "玛雅古典期崩溃", "南部低地城邦相继弃城，北移尤卡坦。", "migration", "high"),
    (1000, None, "蒂瓦纳库", -68.670, -16.550, "蒂瓦纳库废弃", "高原城邦在干旱与内乱中衰落。", "polity", "low"),
    (1168, None, "图拉", -99.340, 20.050, "托尔特克灭亡", "奇琴伊察与墨西哥谷地后继势力并起。", "war", "low"),
    (1325, None, "特诺奇蒂特兰", -99.130, 19.430, "阿兹特克建城", "墨西加人据湖中建岛，联盟渐成。", "polity", "high"),
    (1428, None, "特诺奇蒂特兰", -99.130, 19.430, "三方联盟形成", "特诺奇蒂特兰与特斯科科、特拉科潘结盟。", "polity", "medium"),
    (1438, None, "库斯科", -71.970, -13.530, "印加扩张开端", "帕查库特克即位，库斯科谷地向外征服。", "polity", "high"),
    (1450, None, "库斯科", -71.970, -13.530, "印加路网贯通", "驰道网联结安第斯南北三千公里。", "tech", "medium"),
    (1519, None, "韦拉克鲁斯", -96.130, 19.200, "西班牙登陆墨西哥", "科尔特斯结盟原住民部族向高原推进。", "war", "high"),
    (1521, None, "特诺奇蒂特兰", -99.130, 19.430, "阿兹特克灭亡", "特诺奇蒂特兰陷落，西班牙建墨西哥城。", "war", "high"),
    (1532, None, "卡哈马卡", -78.030, -7.150, "阿塔瓦尔帕被俘", "皮萨罗在卡哈马卡伏击印加皇帝。", "war", "high"),
    (1533, None, "库斯科", -71.970, -13.530, "印加帝国灭亡", "西班牙占库斯科，残余退入山地。", "war", "high"),
    (1600, None, "卡霍基亚", -90.060, 38.570, "密西西比文化终结", "接触前土墩社群大部已废弃。", "polity", "low"),
])

_ev("africa", [
    (-2500, None, "凯尔迈", 30.720, 19.620, "努比亚凯尔迈文化", "尼罗河第二瀑布以北绿洲王国成形。", "polity", "medium"),
    (-1070, None, "纳帕塔", 31.850, 18.550, "库施王国兴起", "努比亚诸部统一，与埃及南部往来。", "polity", "medium"),
    (-750, None, "纳帕塔", 31.850, 18.550, "库施王入埃及", "努比亚王朝一度统治上埃及诸邦。", "war", "low"),
    (-590, None, "麦罗埃", 33.730, 16.940, "库施迁都麦罗埃", "首都南迁至阿克苏姆以北的河谷。", "polity", "medium"),
    (350, None, "麦罗埃", 33.730, 16.940, "库施王国终结", "阿克苏姆与游牧压力下都城废弃。", "war", "low"),
    (100, None, "阿克苏姆", 38.720, 14.130, "阿克苏姆立国", "埃塞俄比亚高原红海贸易强国形成。", "polity", "medium"),
    (300, None, "昆比-萨利赫", -9.180, 15.770, "加纳帝国兴起", "西非萨赫勒黄金贸易王国成形。", "polity", "medium"),
    (330, None, "阿克苏姆", 38.720, 14.130, "阿克苏姆铸金币", "红海贸易货币体系成熟。", "tech", "low"),
    (700, None, "恩加扎尔加穆", 13.390, 13.950, "卡涅姆王国建立", "乍得湖盆地跨洲强权兴起。", "polity", "low"),
    (800, None, "基尔瓦", 39.760, -8.950, "斯瓦希里城邦繁荣", "东非海岸诸城控印度洋香料贸易。", "polity", "medium"),
    (940, None, "阿克苏姆", 38.720, 14.130, "阿克苏姆衰落", "贸易路线南移，高原王国退守山地。", "polity", "low"),
    (1050, None, "马拉喀什", -7.990, 31.630, "穆拉比特兴起", "撒哈拉柏柏尔联盟跨摩洛哥与西苏丹。", "polity", "medium"),
    (1087, None, "加纳", -8.000, 15.000, "穆拉比特征加纳", "西非黄金帝国受柏柏尔势力压制。", "war", "low"),
    (1121, None, "马拉喀什", -7.990, 31.630, "穆瓦希德崛起", "部落宗教运动推翻穆拉比特宗主权。", "polity", "medium"),
    (1100, None, "大津巴布韦", 30.930, -20.270, "石城共同体兴盛", "绍纳人石构建筑与黄金贸易繁荣。", "polity", "medium"),
    (1235, None, "尼亚尼", -10.500, 11.300, "马里帝国建立", "松迪亚塔击败苏苏，曼丁哥人统一。", "polity", "medium"),
    (1269, None, "马拉喀什", -7.990, 31.630, "穆瓦希德终结", "马格里布转入马林王朝诸系。", "polity", "low"),
    (1270, None, "贡德尔", 37.470, 12.600, "所罗门王朝建立", "耶库诺·阿姆拉克复兴埃塞俄比亚王统。", "polity", "medium"),
    (1307, None, "廷巴克图", -3.010, 16.770, "廷巴克图学术兴盛", "桑科雷清真寺成为伊斯兰学问中心。", "religion", "medium"),
    (1340, None, "加奥", 0.040, 16.270, "桑海独立扩张", "索尼王朝据尼日尔河中游，继马里而起。", "polity", "medium"),
    (1350, None, "马里", -10.500, 11.300, "马里极盛转衰", "曼萨·穆萨朝后地方势力渐离。", "polity", "low"),
    (1440, None, "贝宁城", 5.620, 6.340, "贝宁王国立国", "埃多王国青铜工艺与王权体制成形。", "polity", "medium"),
    (1464, None, "加奥", 0.040, 16.270, "桑海帝国鼎盛", "阿斯基亚·穆罕默德整饬行政与伊斯兰教。", "polity", "medium"),
    (1500, None, "基尔瓦", 39.760, -8.950, "葡人扰东非海岸", "葡萄牙舰队劫掠斯瓦希里诸城。", "war", "medium"),
    (1550, None, "大津巴布韦", 30.930, -20.270, "石城废弃", "贸易与政治中心南迁林波波河一带。", "polity", "low"),
    (1591, None, "汤迪比", 0.050, 16.700, "汤迪比战役", "摩洛哥火枪军灭桑海，西非强权瓦解。", "war", "medium"),
    (1600, None, "尼亚尼", -10.500, 11.300, "马里帝国终结", "残余领地被周边诸邦瓜分。", "polity", "low"),
    (1897, None, "贝宁城", 5.620, 6.340, "贝宁王国被征", "英国远征军焚城，贝宁青铜藏品流入欧洲。", "war", "medium"),
    (1900, None, "恩加扎尔加穆", 13.390, 13.950, "卡涅姆-博努终结", "乍得湖盆地王国被法英殖民瓜分。", "war", "low"),
    (1974, None, "贡德尔", 37.470, 12.600, "所罗门王朝终结", "埃塞俄比亚革命废除帝制。", "polity", "medium"),
])

# ---------------------------------------------------------------------------
# 横切年份切片：(year, [(civ, dynasty_id, note), ...])
# 供地球仪「同一时刻的世界上」视图直接读取；dynasty 引用 dynasties.json 标识。
# ---------------------------------------------------------------------------

PARALLEL = [
    (-3300, [
        ("mesopotamia", "mesopotamia-eridu", "欧贝德-乌鲁克早期城市"),
        ("mesopotamia", "mesopotamia-uruk", "文字萌芽"),
        ("egypt", "egypt-naqada", "上埃及前王朝"),
        ("india", "india-indus", "印度河文明早期"),
    ]),
    (-3100, [
        ("mesopotamia", "mesopotamia-eridu", "两河南部聚落"),
        ("mesopotamia", "mesopotamia-uruk", "乌鲁克扩张"),
        ("egypt", "egypt-early-dynastic", "上下埃及统一"),
    ]),
    (-3000, [
        ("mesopotamia", "mesopotamia-eridu", "两河早期城邦"),
        ("mesopotamia", "mesopotamia-uruk", "泥板文书"),
        ("egypt", "egypt-early-dynastic", "早王朝"),
    ]),
    (-2700, [
        ("mesopotamia", "mesopotamia-early-dynastic", "苏美尔城邦争霸"),
        ("egypt", "egypt-old-kingdom", "金字塔时代开端"),
        ("greece", "greece-minoan", "克里特宫殿文明"),
        ("persia", "persia-elam", "埃兰古王国"),
    ]),
    (-2350, [
        ("mesopotamia", "mesopotamia-early-dynastic", "早王朝晚期"),
        ("mesopotamia", "mesopotamia-akkad", "萨尔贡帝国"),
        ("egypt", "egypt-old-kingdom", "古王国盛期"),
        ("persia", "persia-elam", "埃兰"),
    ]),
    (-2100, [
        ("mesopotamia", "mesopotamia-ur-iii", "乌尔第三王朝"),
        ("egypt", "egypt-first-intermediate", "割据第一中间期"),
        ("persia", "persia-elam", "埃兰"),
        ("africa", "africa-kerma", "努比亚凯尔迈"),
    ]),
    (-2000, [
        ("mesopotamia", "mesopotamia-isin-larsa", "伊辛-拉尔萨并立"),
        ("egypt", "egypt-middle-kingdom", "中王国"),
        ("persia", "persia-elam", "埃兰"),
        ("central_asia", "central_asia-bmac", "阿姆河绿洲文化"),
    ]),
    (-1750, [
        ("mesopotamia", "mesopotamia-old-babylon", "汉谟拉比时代"),
        ("egypt", "egypt-middle-kingdom", "中王国晚期"),
        ("greece", "greece-minoan", "米诺斯后期"),
        ("india", "india-indus", "印度河文明晚期"),
        ("persia", "persia-elam", "埃兰"),
    ]),
    (-1600, [
        ("mesopotamia", "mesopotamia-old-babylon", "加喜特前夜"),
        ("egypt", "egypt-second-intermediate", "喜克索斯时期"),
        ("greece", "greece-mycenaean", "迈锡尼兴起"),
        ("america", "america-olmec", "奥尔梅克母文化"),
        ("east_asia", "east_asia-shang", "商朝"),
        ("persia", "persia-elam", "埃兰"),
    ]),
    (-1500, [
        ("egypt", "egypt-new-kingdom", "新王国帝国"),
        ("anatolia", "anatolia-hittite-new", "赫梯新王国"),
        ("greece", "greece-mycenaean", "迈锡尼鼎盛"),
        ("india", "india-indus", "印度河余绪"),
        ("east_asia", "east_asia-shang", "商朝后期"),
        ("persia", "persia-elam", "埃兰"),
    ]),
    (-1200, [
        ("egypt", "egypt-new-kingdom", "新王国晚期"),
        ("greece", "greece-mycenaean", "迈锡尼末叶"),
        ("anatolia", "anatolia-neo-hittite", "新赫梯诸邦"),
        ("mesopotamia", "mesopotamia-middle-assyria", "中亚述"),
        ("east_asia", "east_asia-shang", "商朝末叶"),
        ("persia", "persia-elam", "埃兰"),
    ]),
    (-1000, [
        ("egypt", "egypt-third-intermediate", "第三中间期"),
        ("mesopotamia", "mesopotamia-middle-assyria", "中亚述晚期"),
        ("anatolia", "anatolia-neo-hittite", "叙利亚北部诸邦"),
        ("greece", "greece-dark-age", "黑暗时代"),
        ("africa", "africa-kush", "库施王国"),
        ("east_asia", "east_asia-western-zhou", "西周"),
    ]),
    (-800, [
        ("greece", "greece-archaic", "古风城邦兴起"),
        ("anatolia", "anatolia-phrygia", "弗里吉亚"),
        ("mesopotamia", "mesopotamia-neo-assyria", "新亚述扩张"),
        ("egypt", "egypt-third-intermediate", "埃及分裂"),
        ("africa", "africa-kush", "库施"),
        ("east_asia", "east_asia-spring-autumn", "春秋霸政"),
    ]),
    (-700, [
        ("greece", "greece-archaic", "殖民扩张"),
        ("anatolia", "anatolia-lydia", "吕底亚"),
        ("mesopotamia", "mesopotamia-neo-assyria", "亚述极盛"),
        ("persia", "persia-media", "米底王国"),
        ("america", "america-zapotec", "萨波特克山城"),
        ("east_asia", "east_asia-spring-autumn", "春秋"),
    ]),
    (-600, [
        ("greece", "greece-archaic", "古风时代"),
        ("anatolia", "anatolia-lydia", "吕底亚铸币"),
        ("mesopotamia", "mesopotamia-neo-babylon", "新巴比伦"),
        ("persia", "persia-media", "米底"),
        ("india", "india-vedic", "晚期吠陀"),
        ("america", "america-zapotec", "萨波特克"),
        ("east_asia", "east_asia-spring-autumn", "春秋末叶"),
    ]),
    (-500, [
        ("greece", "greece-classical", "古典城邦"),
        ("persia", "persia-achaemenid", "阿契美尼德帝国"),
        ("mesopotamia", "mesopotamia-neo-babylon", "巴比伦之囚时代"),
        ("anatolia", "anatolia-lydia", "吕底亚末叶"),
        ("india", "india-haryanka", "摩揭陀诃黎央卡"),
        ("east_asia", "east_asia-warring-states", "战国开端"),
        ("america", "america-zapotec", "萨波特克"),
    ]),
    (-400, [
        ("greece", "greece-classical", "伯罗奔尼撒战后"),
        ("persia", "persia-achaemenid", "波斯帝国"),
        ("india", "india-shishunaga", "湿术那伽"),
        ("east_asia", "east_asia-warring-states", "战国变法"),
        ("america", "america-zapotec", "萨波特克"),
        ("africa", "africa-kush", "库施"),
    ]),
    (-330, [
        ("greece", "greece-argead", "亚历山大东侵"),
        ("persia", "persia-achaemenid", "波斯末叶"),
        ("india", "india-nanda", "难陀王朝"),
        ("east_asia", "east_asia-warring-states", "战国"),
    ]),
    (-300, [
        ("greece", "greece-antigonid", "继业者王国"),
        ("persia", "persia-seleucid", "塞琉古亚洲"),
        ("india", "india-maurya", "孔雀王朝"),
        ("east_asia", "east_asia-warring-states", "战国"),
    ]),
    (-200, [
        ("persia", "persia-parthian", "安息兴起"),
        ("india", "india-shunga", "巽伽王朝"),
        ("central_asia", "central_asia-yuezhi", "月氏西迁"),
        ("east_asia", "east_asia-western-han", "西汉"),
        ("greece", "greece-roman", "罗马入希腊"),
    ]),
    (-100, [
        ("persia", "persia-parthian", "安息"),
        ("india", "india-shunga", "巽伽末叶"),
        ("central_asia", "central_asia-yuezhi", "月氏五部"),
        ("east_asia", "east_asia-western-han", "西汉"),
        ("greece", "greece-roman", "罗马行省"),
        ("america", "america-moche", "莫切文化"),
    ]),
    (1, [
        ("rome", "rome-principate", "罗马元首制"),
        ("persia", "persia-parthian", "安息"),
        ("india", "india-satavahana", "萨塔瓦哈纳"),
        ("east_asia", "east_asia-western-han", "西汉末"),
        ("greece", "greece-roman", "罗马统治"),
    ]),
    (100, [
        ("rome", "rome-principate", "罗马帝国前期"),
        ("persia", "persia-parthian", "安息"),
        ("india", "india-satavahana", "德干政权"),
        ("central_asia", "central_asia-kushan", "贵霜帝国"),
        ("east_asia", "east_asia-eastern-han", "东汉"),
        ("africa", "africa-aksum", "阿克苏姆"),
        ("greece", "greece-roman", "罗马统治"),
        ("america", "america-moche", "莫切"),
    ]),
    (200, [
        ("rome", "rome-principate", "罗马帝国"),
        ("persia", "persia-parthian", "安息末叶"),
        ("india", "india-satavahana", "萨塔瓦哈纳末叶"),
        ("central_asia", "central_asia-kushan", "贵霜"),
        ("greece", "greece-roman", "罗马统治"),
        ("america", "america-teotihuacan", "特奥蒂瓦坎"),
        ("america", "america-moche", "莫切"),
        ("africa", "africa-aksum", "阿克苏姆"),
    ]),
    (300, [
        ("rome", "rome-dominate", "戴克里先改革"),
        ("persia", "persia-sasanian", "萨珊王朝"),
        ("central_asia", "central_asia-kushan", "贵霜残余"),
        ("east_asia", "east_asia-jin", "晋朝"),
        ("greece", "greece-roman", "罗马统治"),
        ("america", "america-teotihuacan", "特奥蒂瓦坎"),
        ("america", "america-tiwanaku", "蒂瓦纳库"),
        ("africa", "africa-aksum", "阿克苏姆"),
        ("africa", "africa-ghana", "加纳帝国"),
    ]),
    (400, [
        ("rome", "rome-dominate", "晚期罗马"),
        ("persia", "persia-sasanian", "萨珊"),
        ("india", "india-gupta", "笈多王朝"),
        ("east_asia", "east_asia-northern-southern", "南北朝"),
        ("greece", "greece-byzantine", "拜占庭"),
        ("america", "america-teotihuacan", "特奥蒂瓦坎"),
        ("america", "america-tiwanaku", "蒂瓦纳库"),
        ("africa", "africa-aksum", "阿克苏姆"),
        ("africa", "africa-ghana", "加纳"),
    ]),
    (500, [
        ("rome", "rome-ostrogoth", "东哥特意大利"),
        ("persia", "persia-sasanian", "萨珊"),
        ("india", "india-gupta", "笈多末叶"),
        ("central_asia", "central_asia-hephthalite", "嚈哒"),
        ("east_asia", "east_asia-northern-southern", "南北朝"),
        ("greece", "greece-byzantine", "拜占庭"),
        ("america", "america-wari", "瓦里"),
        ("america", "america-tiwanaku", "蒂瓦纳库"),
        ("africa", "africa-ghana", "加纳"),
    ]),
    (600, [
        ("persia", "persia-sasanian", "萨珊末叶"),
        ("central_asia", "central_asia-turkic", "突厥汗国"),
        ("east_asia", "east_asia-sui", "隋朝"),
        ("greece", "greece-byzantine", "拜占庭"),
        ("america", "america-wari", "瓦里"),
        ("america", "america-maya", "玛雅古典期"),
        ("africa", "africa-ghana", "加纳"),
    ]),
    (700, [
        ("persia", "persia-sasanian", "萨珊终结前夜"),
        ("central_asia", "central_asia-turkic", "后突厥"),
        ("east_asia", "east_asia-tang", "唐朝"),
        ("greece", "greece-byzantine", "拜占庭"),
        ("america", "america-wari", "瓦里"),
        ("africa", "africa-ghana", "加纳"),
        ("africa", "africa-swahili", "斯瓦希里城邦"),
    ]),
    (800, [
        ("india", "india-pala", "波罗王朝"),
        ("india", "india-rashtrakuta", "拉什特拉库塔"),
        ("central_asia", "central_asia-uyghur", "回鹘汗国"),
        ("east_asia", "east_asia-tang", "唐朝中晚期"),
        ("se_asia", "se_asia-angkor", "吴哥王朝"),
        ("se_asia", "se_asia-srivijaya", "室利佛逝"),
        ("greece", "greece-byzantine", "拜占庭"),
        ("africa", "africa-ghana", "加纳"),
        ("africa", "africa-swahili", "东非城邦"),
    ]),
    (900, [
        ("persia", "persia-samanid", "萨曼王朝"),
        ("india", "india-pala", "波罗"),
        ("india", "india-rashtrakuta", "拉什特拉库塔"),
        ("india", "india-chola", "朱罗王朝"),
        ("central_asia", "central_asia-karakhanid", "喀喇汗国"),
        ("se_asia", "se_asia-angkor", "高棉帝国"),
        ("se_asia", "se_asia-pagan", "蒲甘王朝"),
        ("america", "america-toltec", "托尔特克"),
        ("america", "america-mississippian", "密西西比文化"),
        ("africa", "africa-ghana", "加纳末叶"),
    ]),
    (1000, [
        ("persia", "persia-buyid", "白益王朝"),
        ("persia", "persia-ghaznavid", "加兹尼王朝"),
        ("india", "india-pala", "波罗末叶"),
        ("india", "india-chola", "朱罗鼎盛"),
        ("central_asia", "central_asia-karakhanid", "喀喇汗"),
        ("east_asia", "east_asia-song", "宋朝"),
        ("se_asia", "se_asia-angkor", "吴哥"),
        ("se_asia", "se_asia-srivijaya", "室利佛逝"),
        ("greece", "greece-byzantine", "拜占庭"),
        ("africa", "africa-ghana", "加纳"),
    ]),
    (1100, [
        ("persia", "persia-seljuk", "塞尔柱帝国"),
        ("india", "india-chola", "朱罗"),
        ("central_asia", "central_asia-khwarazm", "花剌子模"),
        ("east_asia", "east_asia-song", "北宋末南宋"),
        ("se_asia", "se_asia-angkor", "高棉"),
        ("greece", "greece-byzantine", "拜占庭晚期"),
        ("africa", "africa-almoravid", "穆拉比特"),
        ("america", "america-toltec", "托尔特克末叶"),
    ]),
    (1200, [
        ("persia", "persia-seljuk", "塞尔柱末叶"),
        ("india", "india-delhi-sultanate", "德里苏丹国"),
        ("central_asia", "central_asia-khwarazm", "花剌子模"),
        ("east_asia", "east_asia-song", "南宋"),
        ("se_asia", "se_asia-angkor", "吴哥"),
        ("greece", "greece-byzantine", "拜占庭"),
        ("africa", "africa-mali", "马里帝国"),
        ("america", "america-maya", "玛雅后古典期"),
    ]),
    (1300, [
        ("persia", "persia-ilkhanid", "伊尔汗国"),
        ("india", "india-delhi-sultanate", "德里苏丹国"),
        ("central_asia", "central_asia-chagatai", "察合台汗国"),
        ("east_asia", "east_asia-yuan", "元朝"),
        ("se_asia", "se_asia-angkor", "吴哥末叶"),
        ("se_asia", "se_asia-majapahit", "满者伯夷"),
        ("greece", "greece-latin", "法兰克统治"),
        ("africa", "africa-mali", "马里"),
        ("africa", "africa-songhai", "桑海兴起"),
    ]),
    (1400, [
        ("persia", "persia-timurid", "帖木儿帝国"),
        ("india", "india-vijayanagara", "维查耶纳伽尔"),
        ("india", "india-delhi-sultanate", "德里苏丹国"),
        ("central_asia", "central_asia-chagatai", "察合台"),
        ("east_asia", "east_asia-ming", "明朝"),
        ("se_asia", "se_asia-ayutthaya", "阿瑜陀耶"),
        ("greece", "greece-latin", "拉丁诸邦"),
        ("africa", "africa-mali", "马里末叶"),
        ("africa", "africa-songhai", "桑海"),
        ("america", "america-aztec", "阿兹特克"),
    ]),
    (1500, [
        ("persia", "persia-safavid", "萨法维王朝"),
        ("india", "india-vijayanagara", "南印印度教大国"),
        ("central_asia", "central_asia-shaybanid", "布哈拉汗国"),
        ("east_asia", "east_asia-ming", "明朝中期"),
        ("se_asia", "se_asia-ayutthaya", "阿瑜陀耶"),
        ("greece", "greece-ottoman", "奥斯曼希腊"),
        ("africa", "africa-songhai", "桑海末叶"),
        ("africa", "africa-benin", "贝宁王国"),
        ("america", "america-aztec", "阿兹特克"),
        ("america", "america-inca", "印加帝国"),
    ]),
    (1600, [
        ("persia", "persia-safavid", "萨法维极盛"),
        ("india", "india-mughal", "莫卧儿帝国"),
        ("central_asia", "central_asia-shaybanid", "布哈拉"),
        ("east_asia", "east_asia-ming", "明朝末叶"),
        ("se_asia", "se_asia-toungoo", "东吁王朝"),
        ("greece", "greece-ottoman", "奥斯曼统治"),
        ("africa", "africa-benin", "贝宁"),
    ]),
    (1700, [
        ("india", "india-mughal", "莫卧儿晚期"),
        ("central_asia", "central_asia-kokand", "浩罕汗国"),
        ("central_asia", "central_asia-dzungar", "准噶尔"),
        ("east_asia", "east_asia-qing", "清朝"),
        ("greece", "greece-ottoman", "奥斯曼希腊"),
        ("africa", "africa-benin", "贝宁"),
    ]),
    (1800, [
        ("persia", "persia-qajar", "卡扎尔王朝"),
        ("central_asia", "central_asia-kokand", "浩罕"),
        ("east_asia", "east_asia-qing", "清朝"),
        ("se_asia", "se_asia-konbaung", "贡榜王朝"),
        ("rome", "rome-italy", "意大利王国前夜"),
        ("africa", "africa-benin", "贝宁末叶"),
        ("africa", "africa-solomonic", "所罗门王朝"),
    ]),
]

# ---------------------------------------------------------------------------
# 校验与自检
# ---------------------------------------------------------------------------

def _haversine_km(lon1, lat1, lon2, lat2) -> float:
    r = 6371.0
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dp = math.radians(lat2 - lat1)
    dl = math.radians(lon2 - lon1)
    a = math.sin(dp / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return 2 * r * math.asin(math.sqrt(a))


def _dynasty_rows():
    """按 civ 归组并补 predecessor，返回王朝列表。"""
    rows = []
    by_civ: dict[str, list[dict]] = {}
    for d in DYNASTIES:
        row = dict(d)
        rows.append(row)
        by_civ.setdefault(row["civ"], []).append(row)
    for civ, lst in by_civ.items():
        for i, row in enumerate(lst):
            row["predecessor"] = lst[i - 1]["id"] if i > 0 else None
    return rows, by_civ


def _validate(dyn_rows, by_civ, events, parallel, errs):
    # 枚举与必填
    for d in dyn_rows:
        if d["civ"] not in CIVS:
            errs.append(f"王朝 {d['id']} civ 非法：{d['civ']}")
        if d["confidence"] not in CONFIDENCE:
            errs.append(f"王朝 {d['id']} confidence 非法：{d['confidence']}")
        if d["start"] is not None and d["end"] is not None and d["start"] > d["end"]:
            errs.append(f"王朝 {d['id']} 起止年倒置")
    for e in events:
        if e["civ"] not in CIVS:
            errs.append(f"事件 {e['title']} civ 非法：{e['civ']}")
        if e["kind"] not in EVENT_KINDS:
            errs.append(f"事件 {e['title']} kind 非法：{e['kind']}")
        if e["confidence"] not in CONFIDENCE:
            errs.append(f"事件 {e['title']} confidence 非法")
        if len(e["detail"]) > 80:
            errs.append(f"事件 {e['title']} detail 超 80 字（{len(e['detail'])}）")

    # 数量下限
    if len(dyn_rows) < 160:
        errs.append(f"王朝总数 {len(dyn_rows)} 低于下限 160")
    if len(events) < 400:
        errs.append(f"事件总数 {len(events)} 低于下限 400")
    if len(parallel) < 40:
        errs.append(f"横切年份 {len(parallel)} 低于下限 40")
    for civ in CIVS:
        n = len(by_civ.get(civ, []))
        if n < 8:
            errs.append(f"文明 {civ} 王朝 {n} 条低于下限 8")

    # 同文明内不重叠（并立须在 note 注明）
    for civ, lst in by_civ.items():
        ordered = sorted(lst, key=lambda x: (x["start"] if x["start"] is not None else 0))
        for prev, nxt in zip(ordered, ordered[1:]):
            if prev["end"] is None or nxt["start"] is None:
                continue
            contemporary = prev["id"] in CONTEMPORARY or nxt["id"] in CONTEMPORARY
            if nxt["start"] < prev["end"] and not contemporary:
                errs.append(f"{civ} 王朝 {prev['id']} 与 {nxt['id']} 年代重叠且未登记并立")

    # 事件年份落在所属文明某王朝跨度内
    span_by_civ = {c: [(d["start"], d["end"]) for d in lst] for c, lst in by_civ.items()}
    for e in events:
        spans = span_by_civ.get(e["civ"], [])
        ok = any(s is not None and t is not None and s <= e["year"] <= t for s, t in spans)
        if not ok:
            errs.append(f"事件 {e['year']}《{e['title']}》年份不在 {e['civ']} 任一王朝跨度内")

    # 坐标对拍参考表（100 km）
    for d in dyn_rows:
        if d["lon"] is None or d["lat"] is None:
            continue
        ref = REF_COORDS.get(d["capital"])
        if ref is None:
            errs.append(f"王朝 {d['id']} 首都 {d['capital']} 无参考坐标，须留空或补表")
            continue
        km = _haversine_km(d["lon"], d["lat"], ref[0], ref[1])
        if km > 100:
            errs.append(f"王朝 {d['id']} 首都坐标偏离参考 {km:.1f} km（>100）")

    # 横切引用自洽
    ids = {d["id"] for d in dyn_rows}
    span_map = {d["id"]: (d["start"], d["end"]) for d in dyn_rows}
    for year, pols in parallel:
        for civ, did, note in pols:
            if did not in ids:
                errs.append(f"横切 {year} 引用不存在王朝 {did}")
                continue
            s, t = span_map[did]
            if s is not None and t is not None and not (s <= year <= t):
                errs.append(f"横切 {year} 王朝 {did} 不在跨度内（{s}~{t}）")


def _sample(seq, k):
    """确定性等距抽样，避免运行间抖动。"""
    if len(seq) <= k:
        return list(seq)
    step = len(seq) / k
    return [seq[int(i * step)] for i in range(k)]


def _self_check(dyn_rows, events, parallel):
    """10 王朝坐标 / 8 事件年份文明 / 5 横切覆盖；返回逐条记录。"""
    dyn_sample = _sample(dyn_rows, 10)
    dyn_results = []
    for d in dyn_sample:
        if d["lon"] is None or d["lat"] is None:
            dyn_results.append({"id": d["id"], "check": "coords", "ok": True, "detail": "坐标留空（都城未定）"})
            continue
        ref = REF_COORDS.get(d["capital"])
        km = _haversine_km(d["lon"], d["lat"], ref[0], ref[1]) if ref else None
        dyn_results.append({"id": d["id"], "check": "coords", "ok": km is not None and km <= 100,
                            "detail": f"距参考 {km:.1f} km" if km is not None else "缺参考坐标"})

    ev_sample = _sample(events, 8)
    ev_results = []
    spans: dict[str, list[tuple]] = {}
    for d in dyn_rows:
        spans.setdefault(d["civ"], []).append((d["start"], d["end"]))
    for e in ev_sample:
        ok = any(s is not None and t is not None and s <= e["year"] <= t for s, t in spans.get(e["civ"], []))
        ev_results.append({"id": e.get("id"), "year": e["year"], "civ": e["civ"],
                           "title": e["title"], "check": "year-civ", "ok": ok})

    par_sample = _sample(parallel, 5)
    par_results = []
    ids = {d["id"] for d in dyn_rows}
    span_map = {d["id"]: (d["start"], d["end"]) for d in dyn_rows}
    for year, pols in par_sample:
        bad = [did for _, did, _ in pols if did not in ids]
        span_bad = [did for _, did, _ in pols if did in ids and
                    span_map[did][0] is not None and span_map[did][1] is not None
                    and not (span_map[did][0] <= year <= span_map[did][1])]
        par_results.append({"year": year, "polities": len(pols), "check": "coverage",
                            "ok": not bad and not span_bad, "missing": bad, "spanBad": span_bad})

    return {"dynasties": dyn_results, "events": ev_results, "parallel": par_results}


def _unresolved_rows(dyn_rows):
    """起始年不可考 / 分期有争议的挂账条目。"""
    rows = []
    for d in dyn_rows:
        note = str(d.get("note", ""))
        if d["start"] is None:
            reason = "起始年不可考：仅见考古分期或传说王系，无确切公历年"
            if "城址未定" in note or "位置学界未定" in note:
                reason = "都城故址未定，起始纪年依考古分期区间"
            rows.append(["dynasty", d["id"], reason, d["source"], "low"])
        elif "两说" in note or "争议" in note or "分歧" in note:
            rows.append(["dynasty", d["id"], "王朝分期学界有两说，本表取通行口径并降 confidence",
                         d["source"], d["confidence"]])
    return rows

# ---------------------------------------------------------------------------
# 落盘与清单
# ---------------------------------------------------------------------------

def _build_payloads(dyn_rows, events, parallel, unresolved):
    dynasty_rows = []
    for d in dyn_rows:
        dynasty_rows.append({
            "id": d["id"], "civ": d["civ"],
            "name": {"zh": d["zh"], "orig": d["orig"]},
            "start_year": d["start"], "end_year": d["end"],
            "capital": d["capital"], "capital_lon": d["lon"], "capital_lat": d["lat"],
            "predecessor": d["predecessor"], "source": d["source"],
            "confidence": d["confidence"], "note": d.get("note") or None,
        })

    event_rows = []
    for i, e in enumerate(events, start=1):
        event_rows.append({
            "id": f"ev-{i:04d}", "year": e["year"], "date": e["date"], "civ": e["civ"],
            "place": e["place"], "lon": e["lon"], "lat": e["lat"], "title": e["title"],
            "detail": e["detail"], "kind": e["kind"], "source": e["source"],
            "confidence": e["confidence"],
        })

    slices = []
    for year, pols in parallel:
        slices.append({
            "year": year,
            "polities": [{"civ": c, "dynasty": did, "note": n} for c, did, n in pols],
        })

    dynasties_payload = {
        "schemaVersion": 1, "topic": "civilizations", "layer": "dynasties",
        "note": "十二文明分区王朝序列；公元前为负；起始年不可考写 null 并登记 unresolved；坐标 WGS-84 概位。",
        "civs": [{"code": c, "label": CIV_LABEL[c]} for c in CIVS],
        "dynasties": dynasty_rows,
    }
    events_payload = {
        "schemaVersion": 1, "topic": "civilizations", "layer": "events",
        "note": "里程碑事件：建国/灭亡/战役/法典/技术/宗教起源/迁徙；detail ≤80 字；坐标为今址概位。",
        "events": event_rows,
    }
    parallel_payload = {
        "schemaVersion": 1, "topic": "civilizations", "layer": "parallel",
        "note": "横切年份切片：同一时刻并行的文明与代表政权；dynasty 引用 dynasties.json 标识。",
        "slices": slices,
    }

    tsv_lines = [
        "# civ_unresolved.tsv —— 世界文明年表未解条目清单",
        "# 口径：起始年不可考或分期有争议的条目不硬编年，登记本表待核；# 开头为注释行，不计入清单条数。",
        "# 数据列：kind\tanchor\treason\tsource\tconfidence",
    ]
    for r in unresolved:
        tsv_lines.append("\t".join(r))
    unresolved_text = "\n".join(tsv_lines) + "\n"

    return {
        DYNASTIES_FILE: dynasties_payload,
        EVENTS_FILE: events_payload,
        PARALLEL_FILE: parallel_payload,
        UNRESOLVED_FILE: unresolved_text,
    }


def _sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def _file_rows(name: str, payload) -> int:
    if name == DYNASTIES_FILE:
        return len(payload["dynasties"])
    if name == EVENTS_FILE:
        return len(payload["events"])
    if name == PARALLEL_FILE:
        return len(payload["slices"])
    if name.endswith(".tsv"):
        return sum(1 for line in payload.splitlines() if line.strip() and not line.startswith("#"))
    return 0


def _write_products(docs):
    os.makedirs(TOPIC_DIR, exist_ok=True)
    for name, payload in docs.items():
        path = os.path.join(TOPIC_DIR, name)
        if name.endswith(".json"):
            with open(path, "w", encoding="utf-8") as f:
                json.dump(payload, f, ensure_ascii=False, indent=1)
                f.write("\n")
        else:
            with open(path, "w", encoding="utf-8") as f:
                f.write(payload)


def _build_manifest(docs, counts, validation, self_check):
    files = []
    for name in [DYNASTIES_FILE, EVENTS_FILE, PARALLEL_FILE, UNRESOLVED_FILE]:
        path = os.path.join(TOPIC_DIR, name)
        with open(path, "rb") as f:
            data = f.read()
        files.append({
            "path": f"app/src/main/assets/topics/civilizations/{name}",
            "rows": _file_rows(name, docs[name]),
            "bytes": len(data),
            "sha256": _sha256_bytes(data),
        })
    return {
        "schemaVersion": 1, "topic": "civilizations", "lastUpdated": LAST_UPDATED,
        "counts": counts, "validation": validation, "selfCheck": self_check, "files": files,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description="世界文明年表专题数据构建与校验")
    parser.add_argument("--check", action="store_true", help="只比对清单，不写盘")
    args = parser.parse_args()

    dyn_rows, by_civ = _dynasty_rows()
    events = list(EVENTS)
    parallel = list(PARALLEL)

    errs: list[str] = []
    _validate(dyn_rows, by_civ, events, parallel, errs)
    self_check = _self_check(dyn_rows, events, parallel)
    # 自检任一失败并入错误清单
    for r in self_check["dynasties"]:
        if not r["ok"]:
            errs.append(f"自检王朝坐标未过：{r['id']}（{r['detail']}）")
    for r in self_check["events"]:
        if not r["ok"]:
            errs.append(f"自检事件年份文明未过：{r['year']}《{r['title']}》")
    for r in self_check["parallel"]:
        if not r["ok"]:
            errs.append(f"自检横切 {r['year']} 覆盖不自洽：{r['missing']} {r['spanBad']}")

    unresolved = _unresolved_rows(dyn_rows)
    docs = _build_payloads(dyn_rows, events, parallel, unresolved)

    counts = {
        "dynasties": len(dyn_rows),
        "events": len(events),
        "parallel": len(parallel),
        "unresolved": len(unresolved),
        "byCiv": {c: len(by_civ.get(c, [])) for c in CIVS},
    }
    validation = {"ok": not errs, "errors": errs}

    if not args.check:
        _write_products(docs)
        manifest = _build_manifest(docs, counts, validation, self_check)
        with open(os.path.join(TOPIC_DIR, MANIFEST_FILE), "w", encoding="utf-8") as f:
            json.dump(manifest, f, ensure_ascii=False, indent=1)
            f.write("\n")
        if errs:
            for e in errs:
                print("ERR: " + e)
            print(f"CIV-DATA: FAIL（王朝 {counts['dynasties']} / 事件 {counts['events']} / 横切 {counts['parallel']} / 未解 {counts['unresolved']}；{len(errs)} 项未过）")
            return 1
        print(f"CIV-DATA: OK（王朝 {counts['dynasties']} / 事件 {counts['events']} / 横切 {counts['parallel']} / 未解 {counts['unresolved']}）")
        return 0

    # --check：比对磁盘清单
    manifest_path = os.path.join(TOPIC_DIR, MANIFEST_FILE)
    if not os.path.exists(manifest_path):
        print("ERR: 清单不存在，先跑生成器")
        return 1
    with open(manifest_path, "r", encoding="utf-8") as f:
        on_disk = json.load(f)
    built = _build_manifest(docs, counts, validation, self_check)
    disk_files = {x["path"]: x for x in on_disk.get("files", [])}
    for row in built["files"]:
        d = disk_files.get(row["path"])
        if d is None:
            errs.append(f"清单缺文件条目 {row['path']}")
            continue
        for key in ("rows", "bytes", "sha256"):
            if d.get(key) != row[key]:
                errs.append(f"清单 {row['path']} {key} 不一致：磁盘 {d.get(key)} / 实算 {row[key]}")
    if errs:
        for e in errs:
            print("ERR: " + e)
        print("CIV-DATA: FAIL（清单比对未过）")
        return 1
    print("CIV-DATA: OK（清单比对一致）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
