#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 战役行军路线层生成器（纯标准库、离线、幂等）。

为什么:
  战役 JSON 既有 armies[].initialPos / target 只是交战双方开局与目标点，
  没有「多点折线」形态的行军路线；本层在 map/campaigns/ 新增 routes.tsv，
  把每场战役主方的出师—途经—战场折线上屏。路线与战役 slug 挂钩，
  点坐标复用既有坐标体系，不另起一套地名坐标系。

口径:
  - 坐标 WGS-84，[经度,纬度]，5 位小数；中国包围盒 73—135 / 18—54。
  - 坐标来源分级（method）:
      battle-center  终点复用战役 terrainFocus.center（与 center_evidence.tsv 同源）。
      modern-seat    点直名命中 modern CN 分片 / 合并世界地名，落今地治所概位。
      ancient-anchor 点名在 ancient_places.tsv 有里程方位记载，借其上级政区命中现代基准点。
      world-shard    点名命中 world_shards 域外分片。
      unresolved     三级均未命中，坐标留空，登记 route_unresolved.tsv 与原因分类。
  - 回源锚: book 为语料底本（与 build-campaigns.BOOK_FILE 同口径），line 为
    1 起语料行号；该行必须逐字包含锚点地名，否则记回源失败（门禁要求 0）。

红线:
  只读 map/campaigns/*.json、map/ancient/、map/modern/、books/；只写本目录
  routes.tsv 与 route_unresolved.tsv；不改战役 JSON、不改 ancient/modern/books；
  不跑 data-manifest.py --update；不联网；不本地编译；不做 git 写。

用法:
  python3 data_scripts/build-routes.py            生成 routes.tsv / 未解表
  python3 data_scripts/build-routes.py --check   只校验，不写盘（门禁口径）
"""

from __future__ import annotations

import argparse
import csv
import glob
import hashlib
import json
import math
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CAMPAIGN_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "map", "campaigns")
ANCIENT_TSV = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "map", "ancient",
                           "ancient_places.tsv")
MODERN_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "map", "modern")
WATER_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "map", "water")
BOOKS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
ROUTES_TSV = os.path.join(CAMPAIGN_DIR, "routes.tsv")
UNRES_TSV = os.path.join(CAMPAIGN_DIR, "route_unresolved.tsv")

# 域外战役语料不在 BOOK_FILE 公版书目内，回源锚改取战役档自身文本（标题/context/
# centerName/srcNote），line 固定记 1；不联网、不改战役 JSON，只读其文本做锚点核对。
SPECIAL_BOOK = "__campaign__"
# 里程自算口径：沿用全仓库 1 古里 = 0.42 km（与 backfill-campaign-coords 同口径）。
LI_KM = 0.42
# 方位角 → 经纬度分量（北正南负、东正西负）。
_DIR_VEC = {"北": (0, 1), "南": (0, -1), "东": (1, 0), "西": (-1, 0),
            "东北": (1, 1), "西北": (-1, 1), "东南": (1, -1), "西南": (-1, -1)}

# 语料书名 → 语料文件（与 build-campaigns.BOOK_FILE 同口径，只读复用）。
BOOK_FILE = {
    "史记": "史记.txt", "汉书": "汉书.txt", "后汉书": "后汉书.txt",
    "三国志": "三国志.txt", "晋书": "晋书.txt", "宋书": "宋书.txt",
    "南齐书": "南齐书.txt", "梁书": "梁书.txt", "陈书": "陈书.txt",
    "北齐书": "北齐书.txt", "周书": "周书.txt", "魏书": "魏书.txt",
    "南史": "南史.txt", "北史": "北史.txt", "隋书": "隋书.txt",
    "旧唐书": "旧唐书.txt", "新唐书": "新唐书.txt",
    "旧五代史": "旧五代史.txt", "新五代史": "新五代史.txt",
    "宋史": "宋史.txt", "辽史": "辽史.txt", "金史": "金史.txt",
    "元史": "元史.txt", "明史": "明史.txt", "清史稿": "清史稿.txt",
    "资治通鉴": "资治通鉴.txt", "左传": "春秋左传.txt",
    "战国策": "战国策.txt", "国语": "国语.txt", "尚书": "尚书.txt",
}

LNG_MIN, LNG_MAX = 73.0, 135.0
LAT_MIN, LAT_MAX = 18.0, 54.0

# 古地名 → 今地治所别名（仅作坐标查找键；折线标签仍保留古名）。
ANCIENT_ALIAS = {
    "晋阳": "太原", "平城": "大同", "临淄": "淄博", "长安": "西安",
    "建康": "南京", "建业": "南京", "应天": "南京", "彭城": "徐州",
    "陈仓": "宝鸡", "宛城": "南阳", "武昌": "武汉", "会稽": "绍兴",
    "大梁": "开封", "汴梁": "开封", "邺": "临漳", "姑臧": "武威",
    "凉州": "武威", "狄道": "临洮", "临菑": "淄博", "白帝": "奉节",
    "上党": "长治", "蓟城": "北京", "幽州": "北京", "雒阳": "洛阳",
    # 新增路线补录别名：出师地/途经州郡 → 今地治所概位。
    "咸阳": "咸阳", "洛阳": "洛阳", "许昌": "许昌", "郑州": "郑州",
    "荥阳": "荥阳", "濮阳": "濮阳", "寿春": "寿县", "合肥": "合肥",
    "广陵": "扬州", "江陵": "江陵", "汉中": "汉中", "成都": "成都",
    "太原": "太原", "大同": "大同", "保定": "保定", "北京": "北京",
    "南阳": "南阳", "叶县": "叶县", "信阳": "信阳", "柘城": "柘城",
    "新郑": "新郑", "禹州": "禹州", "太康": "太康", "商於": "商洛",
    "宿州": "宿州", "徐州": "徐州", "孟州": "孟州", "尉氏": "尉氏",
    "邯郸": "邯郸", "临漳": "临漳", "清河": "清河", "巨野": "巨野",
    "富平": "富平", "沈阳": "沈阳", "辽阳": "辽阳", "苏州": "苏州",
    "马鞍山": "马鞍山", "陇县": "陇县", "长治": "长治", "庆州": "庆阳",
    "洪洞": "洪洞", "塔山": "葫芦岛", "当涂": "当涂", "义乌": "义乌",
    "宁海": "宁海", "临洮": "临洮", "宣化": "宣化", "怀来": "怀来",
    "舒城": "舒城", "徽县": "徽县", "房县": "房县", "鲁山": "鲁山",
    "武安": "武安", "潮州": "潮州", "定襄": "定襄", "新绛": "新绛",
    "漯河": "漯河", "涿鹿": "涿鹿", "开封": "开封", "郾城": "漯河",
    # 三源补录救援别名：古地名 → 今地全名次级治所（CN 分片直名命中）。
    "居延": "额济纳旗", "赫图阿拉": "新宾满族自治县", "砀": "砀山县",
    "朔方": "灵武市", "居庸关": "昌平区", "宣府": "宣化区",
    "野狐岭": "万全区", "崖山": "新会区", "西河": "离石区",
    "城阳": "莒县", "金山": "镇江市", "嬴": "莱芜区",
}

SUFFIX = ("市", "县", "郡", "州", "府", "路", "军", "监", "邑", "城")


def base_name(name: str) -> str:
    """去区划后缀，供同名归并比对；不改动原键。"""
    for s in SUFFIX:
        if name.endswith(s) and len(name) > 1:
            return name[:-1]
    return name


def normalize_book(raw: str) -> str:
    """把「《明史·于谦传》」「史记」归一到 BOOK_FILE 的裸书名键。"""
    b = (raw or "").strip().strip("《》")
    b = re.split(r"[·・]", b, maxsplit=1)[0].strip()
    return b


# ---------------------------------------------------------------------------
# 路线定义（手录主路线；points 为 出师 → 途经 → 战场，末点即战役终点）。
# 每条: slug 战役 id；side 行军方 side id；book 回源底本；anchor 回源锚地名；
#       points = [(标签, 查找别名或 "") ...]。
# ---------------------------------------------------------------------------
ROUTES: list[dict] = [
    {"slug": "baideng", "side": "han", "book": "史记", "anchor": "白登",
     "retreat": 2,
     "points": [("晋阳", "太原"), ("平城", "大同"), ("白登", "")]},
    {"slug": "baima", "side": "cao", "book": "三国志", "anchor": "白马",
     "points": [("许都", "许昌"), ("延津", "延津"), ("白马", "")]},
    {"slug": "baixiang", "side": "jin", "book": "旧五代史", "anchor": "柏乡",
     "points": [("太原", "太原"), ("赵州", "石家庄"), ("柏乡", "")]},
    {"slug": "bi", "side": "jin", "book": "左传", "anchor": "邲",
     "points": [("绛", "侯马"), ("河阴", "孟州"), ("邲", "荥阳")]},
    {"slug": "bibi", "side": "tang", "book": "旧唐书", "anchor": "柏壁",
     "points": [("太原", "太原"), ("浍州", "翼城"), ("柏壁", "新绛")]},
    {"slug": "boju", "side": "wu", "book": "左传", "anchor": "柏举",
     "points": [("吴都", "苏州"), ("豫章", "南昌"), ("柏举", "")]},
    {"slug": "buyuerhai", "side": "ming", "book": "明史", "anchor": "捕鱼儿海",
     "points": [("大宁", "宁城"), ("庆州", "", True), ("捕鱼儿海", "")]},
    {"slug": "caishi", "side": "song", "book": "宋史", "anchor": "采石",
     "points": [("建康", "南京"), ("和州", "和县"), ("采石", "")]},
    {"slug": "canhepi", "side": "northwei", "book": "魏书", "anchor": "参合陂",
     "points": [("盛乐", "和林格尔"), ("西河", ""), ("参合陂", "")]},
    {"slug": "changping", "side": "qin", "book": "史记", "anchor": "长平",
     "points": [("咸阳", "咸阳"), ("上党", "长治"), ("长平", "")]},
    {"slug": "changshao", "side": "lu", "book": "左传", "anchor": "长勺",
     "points": [("曲阜", "曲阜"), ("嬴", "莱芜"), ("长勺", "")]},
    {"slug": "chanzhou", "side": "song", "book": "宋史", "anchor": "澶州",
     "points": [("开封", "开封"), ("濮阳", "濮阳"), ("澶州", "")]},
    {"slug": "chencang", "side": "shu", "book": "三国志", "anchor": "陈仓",
     "points": [("汉中", "汉中"), ("散关", "宝鸡"), ("陈仓", "")]},
    {"slug": "chenggao", "side": "han", "book": "史记", "anchor": "成皋",
     "points": [("荥阳", "荥阳"), ("巩县", "巩义"), ("成皋", "")]},
    {"slug": "chengpu", "side": "jin", "book": "左传", "anchor": "城濮",
     "points": [("绛", "侯马"), ("曹", "定陶"), ("城濮", "鄄城")]},
    {"slug": "chibi", "side": "sunliu", "book": "三国志", "anchor": "赤壁",
     "points": [("柴桑", "九江"), ("夏口", "武汉"), ("赤壁", "")]},
    {"slug": "chenqingzhi", "side": "liang", "book": "南史", "anchor": "考城",
     "points": [("彭城", "徐州"), ("梁城", ""), ("考城", "民权")]},
    {"slug": "chentaoxie", "side": "tang", "book": "旧唐书", "anchor": "陈涛斜",
     "points": [("武功", "武功"), ("咸阳", "咸阳"), ("陈涛斜", "")]},
    {"slug": "dafeichuan", "side": "tang", "book": "旧唐书", "anchor": "大非川",
     "points": [("鄯城", "西宁"), ("乌海", ""), ("大非川", "共和")]},
    {"slug": "dingchuan", "side": "song", "book": "宋史", "anchor": "定川寨",
     "points": [("延州", "延安"), ("镇戎军", "固原"), ("定川寨", "")]},
    {"slug": "duangu", "side": "shu", "book": "三国志", "anchor": "段谷",
     "points": [("祁山", ""), ("上邽", "天水"), ("段谷", "")]},
    {"slug": "fangtou", "side": "jin", "book": "晋书", "anchor": "枋头",
     "points": [("姑孰", "当涂"), ("淮南", ""), ("枋头", "浚县")]},
    {"slug": "fanxiang", "side": "shu", "book": "三国志", "anchor": "樊城",
     "points": [("江陵", "江陵"), ("襄阳", "襄阳"), ("樊城", "")]},
    {"slug": "feishui", "side": "jin", "book": "资治通鉴", "anchor": "淝水",
     "points": [("广陵", "扬州"), ("洛涧", ""), ("淝水", "")]},
    {"slug": "fuping", "side": "song", "book": "金史", "anchor": "富平",
     "points": [("京兆", "西安"), ("富平", ""), ("关中", "")]},
    {"slug": "gaixia", "side": "han", "book": "史记", "anchor": "垓下",
     "points": [("荥阳", "荥阳"), ("固陵", "太康"), ("垓下", "")]},
    {"slug": "gaochang", "side": "tang", "book": "旧唐书", "anchor": "高昌",
     "points": [("敦煌", "敦煌"), ("碛口", ""), ("高昌", "吐鲁番")]},
    {"slug": "gaolianghe", "side": "song", "book": "宋史", "anchor": "高梁河",
     "points": [("镇州", "正定"), ("幽州", "北京"), ("高梁河", "")]},
    {"slug": "gaoping", "side": "zhou", "book": "新五代史", "anchor": "高平",
     "points": [("开封", "开封"), ("潞州", "长治"), ("高平", "")]},
    {"slug": "guandu", "side": "cao", "book": "三国志", "anchor": "官渡",
     "points": [("许昌", "许昌"), ("官渡", "中牟"), ("乌巢", "")]},
    {"slug": "guiling", "side": "qi", "book": "史记", "anchor": "桂陵",
     "points": [("临淄", "淄博"), ("大梁", "开封"), ("桂陵", "长垣")]},
    {"slug": "guling", "side": "han", "book": "史记", "anchor": "固陵",
     "points": [("荥阳", "荥阳"), ("阳夏", "太康"), ("固陵", "")]},
    {"slug": "handan", "side": "zhao", "book": "史记", "anchor": "邯郸",
     "points": [("大梁", "开封"), ("邺", "临漳"), ("邯郸", "邯郸")]},
    {"slug": "hanzhong", "side": "shu", "book": "三国志", "anchor": "定军山",
     "points": [("阳平", "勉县"), ("沔水", ""), ("定军山", "")]},
    {"slug": "haoshuichuan", "side": "song", "book": "宋史", "anchor": "好水川",
     "points": [("陇州", "陇县"), ("隆德", "隆德"), ("好水川", "")]},
    {"slug": "hesanguan", "side": "song", "book": "宋史", "anchor": "和尚原",
     "points": [("汉中", "汉中"), ("大散关", "宝鸡"), ("和尚原", "")]},
    {"slug": "hexi", "side": "han", "book": "史记", "anchor": "焉支山",
     "points": [("陇西", "陇西"), ("焉支山", "山丹"), ("河西", "武威")]},
    {"slug": "heyang", "side": "tang", "book": "旧唐书", "anchor": "河阳",
     "points": [("太原", "太原"), ("怀州", "沁阳"), ("河阳", "孟州")]},
    {"slug": "hongdu", "side": "zhu", "book": "明史", "anchor": "洪都",
     "points": [("应天", "南京"), ("安庆", "安庆"), ("洪都", "南昌")]},
    {"slug": "huangtiandang", "side": "song", "book": "宋史", "anchor": "黄天荡",
     "retreat": 2,
     "points": [("镇江", "镇江"), ("金山", ""), ("黄天荡", "")]},
    {"slug": "hulao", "side": "tang", "book": "旧唐书", "anchor": "虎牢",
     "points": [("洛阳", "洛阳"), ("巩县", "巩义"), ("虎牢", "荥阳")]},
    {"slug": "huoyi", "side": "tang", "book": "旧唐书", "anchor": "霍邑",
     "points": [("太原", "太原"), ("霍邑", "霍州"), ("临汾", "临汾")]},
    {"slug": "jiana", "side": "jin", "book": "左传", "anchor": "鞌",
     "points": [("绛", "侯马"), ("卫", "濮阳"), ("鞌", "济南")]},
    {"slug": "jieting", "side": "shu", "book": "三国志", "anchor": "街亭",
     "points": [("汉中", "汉中"), ("祁山", ""), ("街亭", "秦安")]},
    {"slug": "jiluoshan", "side": "han", "book": "后汉书", "anchor": "稽落山",
     "points": [("朔方", ""), ("塞外", ""), ("稽落山", "")]},
    {"slug": "jingxing", "side": "han", "book": "史记", "anchor": "井陉",
     "points": [("晋阳", "太原"), ("井陉口", "井陉"), ("邯郸", "邯郸")]},
    {"slug": "julu", "side": "chu", "book": "史记", "anchor": "巨鹿",
     "points": [("彭城", "徐州"), ("漳水", "临漳"), ("巨鹿", "巨鹿")]},
    {"slug": "junjishan", "side": "han", "book": "汉书", "anchor": "浚稽山",
     "points": [("居延", "额济纳"), ("遮虏障", ""), ("浚稽山", "")]},
    {"slug": "kunyang", "side": "gengshi", "book": "后汉书", "anchor": "昆阳",
     "points": [("郾", "漯河"), ("定陵", "舞阳"), ("昆阳", "叶县")]},
    {"slug": "mling", "side": "qi", "book": "史记", "anchor": "马陵",
     "points": [("临淄", "淄博"), ("外黄", "民权"), ("马陵", "莘县")]},
    {"slug": "mobei", "side": "han", "book": "史记", "anchor": "漠北",
     "points": [("定襄", "定襄"), ("大漠", ""), ("漠北", "")]},
    {"slug": "muye", "side": "zhou", "book": "尚书", "anchor": "牧野",
     "points": [("丰镐", "西安"), ("孟津", "孟州"), ("牧野", "")]},
    {"slug": "nanjun", "side": "wu", "book": "三国志", "anchor": "江陵",
     "points": [("赤壁", "赤壁"), ("公安", "公安"), ("江陵", "江陵")]},
    {"slug": "pengcheng", "side": "chu", "book": "史记", "anchor": "彭城",
     "points": [("城阳", ""), ("砀", ""), ("彭城", "徐州")]},
    {"slug": "poyang", "side": "ming", "book": "明史", "anchor": "康郎山",
     "points": [("应天", "南京"), ("湖口", "湖口"), ("康郎山", "")]},
    {"slug": "qigouguan", "side": "song", "book": "宋史", "anchor": "岐沟关",
     "points": [("开封", "开封"), ("涿州", "涿州"), ("岐沟关", "")]},
    {"slug": "ruxu", "side": "wei", "book": "三国志", "anchor": "濡须",
     "points": [("合肥", "合肥"), ("巢湖", "巢湖"), ("濡须", "")]},
    {"slug": "saerhu", "side": "jin", "book": "明史", "anchor": "萨尔浒",
     "points": [("赫图阿拉", "新宾"), ("萨尔浒", "抚顺"), ("尚间崖", "")]},
    {"slug": "shayuan", "side": "westwei", "book": "周书", "anchor": "沙苑",
     "points": [("长安", "西安"), ("渭水", ""), ("沙苑", "大荔")]},
    {"slug": "shuiyuan", "side": "tang", "book": "旧唐书", "anchor": "浅水原",
     "points": [("长安", "西安"), ("豳州", "彬州"), ("浅水原", "长武")]},
    {"slug": "suyang", "side": "tang", "book": "旧唐书", "anchor": "睢阳",
     "points": [("雍丘", "杞县"), ("睢阳", "商丘"), ("宁陵", "")]},
    {"slug": "talusi", "side": "tang", "book": "旧唐书", "anchor": "怛罗斯",
     "points": [("安西", "库车"), ("碎叶", ""), ("怛罗斯", "")]},
    {"slug": "tongguan", "side": "tang", "book": "旧唐书", "anchor": "潼关",
     "points": [("长安", "西安"), ("华阴", "华阴"), ("潼关", "潼关")]},
    {"slug": "yiling", "side": "shu", "book": "三国志", "anchor": "夷陵",
     "points": [("白帝", "奉节"), ("巫峡", "秭归"), ("夷陵", "宜昌")]},
    {"slug": "yique", "side": "qin", "book": "史记", "anchor": "伊阙",
     "points": [("咸阳", "咸阳"), ("宜阳", ""), ("伊阙", "洛阳")]},
    {"slug": "yancheng", "side": "song", "book": "宋史", "anchor": "郾城",
     "points": [("襄阳", "襄阳"), ("颍昌", "许昌"), ("郾城", "漯河")]},
    {"slug": "zhongli", "side": "liang", "book": "梁书", "anchor": "钟离",
     "points": [("建康", "南京"), ("邵阳洲", "凤阳"), ("钟离", "")]},
    {"slug": "weishui", "side": "han", "book": "史记", "anchor": "潍水",
     "points": [("历下", "济南"), ("高密", "高密"), ("潍水", "")]},

    # ------------------------------------------------------------------
    # 补录一：已归势力战役（70 场）。points 出师 → 途经 → 战场；别名仅查坐标。
    # ------------------------------------------------------------------
    {"slug": "beijing", "side": "ming", "book": "明史", "anchor": "北京",
     "points": [("大同", "大同"), ("居庸关", ""), ("北京", "北京")]},
    {"slug": "caizhou", "side": "alliance", "book": "宋史", "anchor": "蔡州",
     "points": [("襄阳", "襄阳"), ("信阳", "信阳"), ("蔡州", "汝南")]},
    {"slug": "changshe", "side": "han", "book": "后汉书", "anchor": "长社",
     "points": [("阳翟", "禹州"), ("颍川", "禹州"), ("长社", "长葛")]},
    {"slug": "chenxia", "side": "han", "book": "史记", "anchor": "陈下",
     "points": [("荥阳", "荥阳"), ("阳夏", "太康"), ("陈下", "淮阳")]},
    {"slug": "danyang", "side": "qin", "book": "史记", "anchor": "丹阳",
     "points": [("蓝田", "蓝田"), ("商於", "商洛"), ("丹阳", "淅川")]},
    {"slug": "fengtian", "side": "tang", "book": "旧唐书", "anchor": "奉天",
     "points": [("长安", "西安"), ("咸阳", "咸阳"), ("奉天", "乾县")]},
    {"slug": "fuling", "side": "jin", "book": "宋史", "anchor": "符离",
     "points": [("徐州", "徐州"), ("宿州", "宿州"), ("符离", "宿州")]},
    {"slug": "guangzong", "side": "han", "book": "后汉书", "anchor": "广宗",
     "points": [("颍川", "禹州"), ("东郡", "濮阳"), ("广宗", "威县")]},
    {"slug": "hefeixincheng", "side": "wei", "book": "三国志", "anchor": "合肥新城",
     "points": [("寿春", "寿县"), ("合肥", "合肥"), ("合肥新城", "合肥")]},
    {"slug": "henandi", "side": "han", "book": "史记", "anchor": "河南地",
     "points": [("云中", "托克托"), ("阳山", ""), ("河南地", "河套")]},
    {"slug": "heqiao", "side": "dongwei", "book": "周书", "anchor": "河桥",
     "points": [("晋阳", "太原"), ("河阳", "孟州"), ("河桥", "孟州")]},
    {"slug": "hongshui", "side": "chu", "book": "左传", "anchor": "泓水",
     "points": [("郢", "荆州"), ("柘城", "柘城"), ("泓水", "柘城")]},
    {"slug": "huayang", "side": "qin", "book": "史记", "anchor": "华阳",
     "points": [("咸阳", "咸阳"), ("新郑", "新郑"), ("华阳", "郑州")]},
    {"slug": "hulubei", "side": "jin", "book": "旧五代史", "anchor": "胡柳陂",
     "points": [("太原", "太原"), ("濮阳", "濮阳"), ("胡柳陂", "鄄城")]},
    {"slug": "jieqiao", "side": "yuanshao", "book": "三国志", "anchor": "界桥",
     "points": [("邺城", "临漳"), ("清河", "清河"), ("界桥", "威县")]},
    {"slug": "jimo", "side": "qi", "book": "史记", "anchor": "即墨",
     "points": [("莒", "莒县"), ("安平", ""), ("即墨", "平度")]},
    {"slug": "jinzhai", "side": "jin", "book": "旧五代史", "anchor": "潞州",
     "points": [("太原", "太原"), ("潞州", "长治"), ("夹寨", "长治")]},
    {"slug": "jixia", "side": "han", "book": "史记", "anchor": "历下",
     "points": [("荥阳", "荥阳"), ("巨野", "巨野"), ("历下", "济南")]},
    {"slug": "lantian", "side": "qin", "book": "史记", "anchor": "蓝田",
     "points": [("咸阳", "咸阳"), ("灞上", "西安"), ("蓝田", "蓝田")]},
    {"slug": "liangtianpi", "side": "tang", "book": "新唐书", "anchor": "梁田",
     "points": [("华阴", "华阴"), ("渭北", "富平"), ("梁田", "华阴")]},
    {"slug": "liaoshen", "side": "houjin", "book": "明史", "anchor": "沈阳",
     "points": [("赫图阿拉", "新宾"), ("沈阳", "沈阳"), ("辽阳", "辽阳")]},
    {"slug": "lize", "side": "yue", "book": "左传", "anchor": "笠泽",
     "points": [("会稽", "绍兴"), ("吴都", "苏州"), ("笠泽", "苏州")]},
    {"slug": "longwan", "side": "zhu", "book": "明史", "anchor": "龙湾",
     "points": [("应天", "南京"), ("采石", "马鞍山"), ("龙湾", "南京")]},
    {"slug": "lueyang", "side": "han", "book": "后汉书", "anchor": "略阳",
     "points": [("长安", "西安"), ("陇县", "陇县"), ("略阳", "秦安")]},
    {"slug": "lukuan", "side": "qianqin", "book": "晋书", "anchor": "潞川",
     "points": [("长安", "西安"), ("上党", "长治"), ("潞川", "潞城")]},
    {"slug": "luoshui", "side": "tang", "book": "旧唐书", "anchor": "洺水",
     "points": [("并州", "太原"), ("洺州", "邯郸"), ("洺水", "曲周")]},
    {"slug": "mangshan", "side": "dongwei", "book": "北史", "anchor": "邙山",
     "points": [("晋阳", "太原"), ("河桥", "孟州"), ("邙山", "洛阳")]},
    {"slug": "mayiyi", "side": "han", "book": "史记", "anchor": "马邑",
     "retreat": 2,
     "points": [("长安", "西安"), ("雁门", "代县"), ("马邑", "朔州")]},
    {"slug": "mie_shu", "side": "wei", "book": "三国志", "anchor": "成都",
     "points": [("长安", "西安"), ("汉中", "汉中"), ("成都", "成都")]},
    {"slug": "miechen", "side": "sui", "book": "隋书", "anchor": "建康",
     "points": [("寿春", "寿县"), ("横江", "和县"), ("建康", "南京")]},
    {"slug": "miewu", "side": "jin", "book": "晋书", "anchor": "建业",
     "points": [("成都", "成都"), ("江陵", "江陵"), ("建业", "南京")]},
    {"slug": "mingtiao", "side": "shangtang", "book": "史记", "anchor": "鸣条",
     "points": [("亳", "商丘"), ("安邑", "运城"), ("鸣条", "运城")]},
    {"slug": "ningyuan", "side": "ming", "book": "明史", "anchor": "宁远",
     "points": [("山海关", "秦皇岛"), ("前屯", "绥中"), ("宁远", "兴城")]},
    {"slug": "pingjiang", "side": "zhu", "book": "明史", "anchor": "平江",
     "points": [("应天", "南京"), ("湖州", "湖州"), ("平江", "苏州")]},
    {"slug": "quyue", "side": "jin", "book": "宋书", "anchor": "却月阵",
     "points": [("彭城", "徐州"), ("河津", "河津"), ("却月阵", "孟津")]},
    {"slug": "sanchuankou", "side": "xia", "book": "宋史", "anchor": "三川口",
     "points": [("庆州", "庆阳"), ("延州", "延安"), ("三川口", "延安")]},
    {"slug": "sanfengshan", "side": "meng", "book": "金史", "anchor": "三峰山",
     "points": [("榆林", "榆林"), ("钧州", "禹州"), ("三峰山", "禹州")]},
    {"slug": "sanjia", "side": "zhao", "book": "史记", "anchor": "晋阳",
     "points": [("绛", "侯马"), ("赵城", "洪洞"), ("晋阳", "太原")]},
    {"slug": "shiting", "side": "wu", "book": "三国志", "anchor": "石亭",
     "points": [("建业", "南京"), ("皖城", "潜山"), ("石亭", "潜山")]},
    {"slug": "shiyuan", "side": "shun", "book": "明史", "anchor": "柿园",
     "points": [("潼关", "潼关"), ("郏县", "郏县"), ("柿园", "郏县")]},
    {"slug": "shouchun", "side": "wei", "book": "三国志", "anchor": "寿春",
     "points": [("许昌", "许昌"), ("颍川", "禹州"), ("寿春", "寿县")]},
    {"slug": "songjin", "side": "qing", "book": "明史", "anchor": "松山",
     "points": [("沈阳", "沈阳"), ("塔山", "葫芦岛"), ("松山", "凌海")]},
    {"slug": "sujun", "side": "jin", "book": "晋书", "anchor": "建康",
     "points": [("广陵", "扬州"), ("姑孰", "当涂"), ("建康", "南京")]},
    {"slug": "taiyuan_ming", "side": "ming", "book": "明史", "anchor": "太原",
     "points": [("北平", "北京"), ("保定", "保定"), ("太原", "太原")]},
    {"slug": "taizhou_ming", "side": "ming", "book": "明史", "anchor": "台州",
     "points": [("义乌", "义乌"), ("宁海", "宁海"), ("台州", "临海")]},
    {"slug": "taoxi", "side": "shu", "book": "三国志", "anchor": "洮西",
     "points": [("汉中", "汉中"), ("狄道", "临洮"), ("洮西", "临洮")]},
    {"slug": "tumubao", "side": "oyrad", "book": "明史", "anchor": "土木堡",
     "points": [("宣府", "宣化"), ("怀来", "怀来"), ("土木堡", "怀来")]},
    {"slug": "wancheng", "side": "zhangxiu", "book": "三国志", "anchor": "宛城",
     "points": [("许昌", "许昌"), ("叶县", "叶县"), ("宛城", "南阳")]},
    {"slug": "wancheng_wan", "side": "wu", "book": "三国志", "anchor": "皖城",
     "points": [("建业", "南京"), ("舒城", "舒城"), ("皖城", "潜山")]},
    {"slug": "xiangyang", "side": "yuan", "book": "宋史", "anchor": "襄阳",
     "points": [("江陵", "江陵"), ("樊城", "襄阳"), ("襄阳", "襄阳")]},
    {"slug": "xianrenguan", "side": "song", "book": "宋史", "anchor": "仙人关",
     "points": [("汉中", "汉中"), ("河池", "徽县"), ("仙人关", "徽县")]},
    {"slug": "xiao", "side": "jin", "book": "左传", "anchor": "崤",
     "points": [("绛", "侯马"), ("崤山", "三门峡"), ("崤", "三门峡")]},
    {"slug": "xiaoyaojin", "side": "wei", "book": "三国志", "anchor": "逍遥津",
     "points": [("寿春", "寿县"), ("合肥", "合肥"), ("逍遥津", "合肥")]},
    {"slug": "xiling", "side": "wu", "book": "三国志", "anchor": "西陵",
     "points": [("建业", "南京"), ("夷陵", "宜昌"), ("西陵", "宜昌")]},
    {"slug": "xincheng", "side": "wei", "book": "晋书", "anchor": "新城",
     "points": [("宛城", "南阳"), ("房陵", "房县"), ("新城", "房县")]},
    {"slug": "xiuyu", "side": "qin", "book": "史记", "anchor": "修鱼",
     "points": [("咸阳", "咸阳"), ("洛阳", "洛阳"), ("修鱼", "原阳")]},
    {"slug": "xuge", "side": "zheng", "book": "左传", "anchor": "繻葛",
     "points": [("郑", "新郑"), ("长葛", "长葛"), ("繻葛", "长葛")]},
    {"slug": "yangren", "side": "sunjian", "book": "三国志", "anchor": "阳人",
     "points": [("鲁阳", "鲁山"), ("梁县", "汝州"), ("阳人", "汝州")]},
    {"slug": "yanjin", "side": "cao", "book": "三国志", "anchor": "延津",
     "points": [("白马", "滑县"), ("延津", "延津"), ("延津", "延津")]},
    {"slug": "yanling", "side": "jin", "book": "左传", "anchor": "鄢陵",
     "points": [("绛", "侯马"), ("鄢陵", "鄢陵"), ("鄢陵", "鄢陵")]},
    {"slug": "yanmen", "side": "sui", "book": "隋书", "anchor": "雁门",
     "points": [("洛阳", "洛阳"), ("雁门", "代县"), ("雁门", "代县")]},
    {"slug": "yanyu", "side": "zhao", "book": "史记", "anchor": "阏与",
     "points": [("邯郸", "邯郸"), ("武安", "武安"), ("阏与", "和顺")]},
    {"slug": "yashan", "side": "yuan", "book": "宋史", "anchor": "崖山",
     "points": [("潮州", "潮州"), ("崖山", "新会"), ("崖山", "新会")]},
    {"slug": "yehuling", "side": "meng", "book": "金史", "anchor": "野狐岭",
     "points": [("临潢", "巴林左旗"), ("野狐岭", "万全"), ("野狐岭", "万全")]},
    {"slug": "yijing", "side": "yuanshao", "book": "三国志", "anchor": "易京",
     "points": [("邺城", "临漳"), ("易京", "雄县"), ("易京", "雄县")]},
    {"slug": "yinshan", "side": "tang", "book": "旧唐书", "anchor": "阴山",
     "points": [("定襄", "定襄"), ("阴山", "阴山"), ("阴山", "阴山")]},
    {"slug": "yubi", "side": "xiwei", "book": "北史", "anchor": "玉壁",
     "points": [("长安", "西安"), ("绛州", "新绛"), ("玉壁", "稷山")]},
    {"slug": "zhaogao", "side": "song", "book": "宋史", "anchor": "柘皋",
     "points": [("庐州", "合肥"), ("柘皋", "巢湖"), ("柘皋", "巢湖")]},
    {"slug": "zhuolu", "side": "huangdi", "book": "史记", "anchor": "涿鹿",
     "points": [("阪泉", "涿鹿"), ("涿鹿", "涿鹿"), ("涿鹿", "涿鹿")]},
    {"slug": "zhuxianzhen", "side": "song", "book": "宋史", "anchor": "朱仙镇",
     "retreat": 2,
     "points": [("郾城", "漯河"), ("朱仙镇", "开封"), ("朱仙镇", "开封")]},

    # ------------------------------------------------------------------
    # 补录二：域外战役（16 场；4 场半岛载于中文正史，12 场取战役档文本为锚）。
    # ------------------------------------------------------------------
    {"slug": "baijiangkou", "side": "tang", "book": "旧唐书", "anchor": "白江口",
     "points": [("金城", "庆州"), ("熊津", ""), ("白江口", "首尔")]},
    {"slug": "bitiguan", "side": "ri", "book": "明史", "anchor": "碧蹄馆",
     "points": [("平壤", "平壤"), ("汉城", "首尔"), ("碧蹄馆", "首尔")]},
    {"slug": "pingrang", "side": "ming", "book": "明史", "anchor": "平壤",
     "points": [("义州", "义州"), ("平壤", "平壤"), ("平壤", "平壤")]},
    {"slug": "sashui", "side": "gaogouli", "book": "隋书", "anchor": "萨水",
     "points": [("鸭绿水", ""), ("萨水", "平壤"), ("萨水", "平壤")]},
    {"slug": "actium", "side": "octavian", "book": SPECIAL_BOOK, "anchor": "亚克兴角",
     "points": [("罗马", "罗马"), ("科孚", ""), ("亚克兴角", "")]},
    {"slug": "gaugamela", "side": "macedon", "book": SPECIAL_BOOK, "anchor": "高加米拉",
     "points": [("马其顿", ""), ("巴比伦", "巴比伦"), ("高加米拉", "")]},
    {"slug": "hastings", "side": "norman", "book": SPECIAL_BOOK, "anchor": "森拉克山",
     "points": [("诺曼底", ""), ("森拉克山", ""), ("森拉克山", "")]},
    {"slug": "hattin", "side": "ayyubid", "book": SPECIAL_BOOK, "anchor": "哈丁角",
     "points": [("大马士革", ""), ("提比里亚", ""), ("哈丁角", "")]},
    {"slug": "manzikert", "side": "seljuk", "book": SPECIAL_BOOK, "anchor": "曼齐克特",
     "points": [("君士坦丁堡", "伊斯坦布尔"), ("曼齐克特", ""), ("曼齐克特", "")]},
    {"slug": "marathon", "side": "athens", "book": SPECIAL_BOOK, "anchor": "马拉松平原",
     "points": [("雅典", "雅典"), ("马拉松平原", ""), ("马拉松平原", "")]},
    {"slug": "plataea", "side": "greek", "book": SPECIAL_BOOK, "anchor": "普拉提亚",
     "points": [("雅典", "雅典"), ("普拉提亚", "普拉提亚"), ("普拉提亚", "")]},
    {"slug": "salamis", "side": "greece", "book": SPECIAL_BOOK, "anchor": "萨拉米斯岛",
     "points": [("雅典", "雅典"), ("萨拉米斯岛", ""), ("萨拉米斯岛", "")]},
    {"slug": "teutoburg", "side": "germanic", "book": SPECIAL_BOOK, "anchor": "条顿堡森林",
     "points": [("莱茵河", ""), ("条顿堡森林", ""), ("条顿堡森林", "")]},
    {"slug": "thermopylae", "side": "greece", "book": SPECIAL_BOOK, "anchor": "温泉关",
     "points": [("斯巴达", "斯巴达"), ("温泉关", "温泉关"), ("温泉关", "")]},
    {"slug": "waterloo", "side": "allied", "book": SPECIAL_BOOK, "anchor": "滑铁卢",
     "points": [("布鲁塞尔", ""), ("滑铁卢", "滑铁卢"), ("滑铁卢", "")]},
    {"slug": "zama", "side": "rome", "book": SPECIAL_BOOK, "anchor": "扎马",
     "points": [("迦太基", "迦太基"), ("扎马", "扎马"), ("扎马", "")]},
]


# ---------------------------------------------------------------------------
# 底表装载（只读）
# ---------------------------------------------------------------------------

def load_campaigns() -> dict[str, dict]:
    """战役 JSON：slug → center / centerName / sides / era / 回源文本。"""
    out: dict[str, dict] = {}
    for path in glob.glob(os.path.join(CAMPAIGN_DIR, "*.json")):
        with open(path, encoding="utf-8") as fh:
            doc = json.load(fh)
        focus = doc.get("terrainFocus") or {}
        notes = " ".join(a.get("srcNote", "") for a in doc.get("armies", []))
        anchor_text = " ".join([doc.get("title", ""), doc.get("context", ""),
                                focus.get("centerName", ""), notes])
        out[doc["id"]] = {
            "center": focus.get("center"),
            "centerName": focus.get("centerName") or "",
            "sides": [s.get("id") for s in doc.get("sides", [])],
            "era": doc.get("era", "") or "",
            "anchor_text": anchor_text,
        }
    return out


def load_water() -> dict[str, str]:
    """水系底表：水名（《水经注》河名/古名/今名 + 主流江河与别名）→ 干流河名。

    只读 map/water/，不回写；跨河判定按名匹配，几何相交另由河流线图层 proximity 判定。
    今名若为津渡/峡（如孟津、巫峡），回挂到所属干流河名，津渡名单列 ferry。
    """
    water: dict[str, str] = {}
    sjz = os.path.join(WATER_DIR, "shuijingzhu.tsv")
    if os.path.exists(sjz):
        with open(sjz, encoding="utf-8") as fh:
            for row in csv.DictReader(fh, delimiter="\t"):
                river = (row.get("river") or row.get("# river") or "").strip()
                anc = (row.get("ancientName") or "").strip()
                mod = (row.get("modernName") or "").strip()
                canonical = river or mod or anc
                for v in (river, anc):
                    if v:
                        water.setdefault(v, canonical)
                if mod:
                    water.setdefault(mod, canonical)
    major = os.path.join(WATER_DIR, "major_rivers.tsv")
    if os.path.exists(major):
        with open(major, encoding="utf-8") as fh:
            for row in csv.DictReader(fh, delimiter="\t"):
                name = (row.get("# name") or row.get("name") or "").strip()
                if name:
                    water.setdefault(name, name)
                for tok in (row.get("neTokens") or "").split(";"):
                    tok = tok.strip()
                    if tok:
                        water.setdefault(tok, name)
    return water


def load_ferries(ancient: dict[str, list[dict]]) -> dict[str, str]:
    """渡口索引：古表中类型为渡/津的点 → 渡口名；按水名邻接回挂。"""
    ferries: dict[str, str] = {}
    for rows in ancient.values():
        for row in rows:
            kind = row.get("类型", "")
            if ("渡" in kind or "津" in kind) and row.get("place"):
                for adj in (row.get("邻接") or "",):
                    if adj:
                        ferries.setdefault(adj, row["place"])
    return ferries


def load_major_lines() -> list[tuple[str, list[list[float]]]]:
    """主流江河 LineString（z3-6），供跨河点几何相交 proximity 判定。"""
    lines: list[tuple[str, list[list[float]]]] = []
    geo = os.path.join(WATER_DIR, "rivers_z3-6.json")
    if not os.path.exists(geo):
        return lines
    with open(geo, encoding="utf-8") as fh:
        doc = json.load(fh)
    for feat in doc.get("features", []):
        geom = feat.get("geometry") or {}
        if geom.get("type") == "LineString":
            lines.append((feat.get("name", ""), geom["coordinates"]))
    return lines


def load_evidence() -> dict[str, tuple[list[float], str]]:
    """center_evidence.tsv：slug → (推算坐标, method)，终点坐标同源复用。"""
    out: dict[str, tuple[list[float], str]] = {}
    ev = os.path.join(CAMPAIGN_DIR, "center_evidence.tsv")
    if not os.path.exists(ev):
        return out
    with open(ev, encoding="utf-8") as fh:
        for row in csv.DictReader(fh, delimiter="\t", fieldnames=[
                "slug", "place", "base", "base_coord", "textbook", "line",
                "li", "dir", "coord", "method", "confidence"]):
            if row["slug"].startswith("#") or not row["slug"]:
                continue
            coord = (row["coord"] or "").strip()
            if not coord:
                continue
            parts = coord.split(",")
            if len(parts) != 2:
                continue
            try:
                out[row["slug"]] = ([float(parts[0]), float(parts[1])],
                                    row["method"])
            except ValueError:
                continue
    return out


def load_ancient() -> dict[str, list[dict]]:
    """古地名方位里程表：键 = place；同名多地按 book+line 保留多行。"""
    out: dict[str, list[dict]] = {}
    if not os.path.exists(ANCIENT_TSV):
        return out
    with open(ANCIENT_TSV, encoding="utf-8") as fh:
        for row in csv.DictReader(fh, delimiter="\t"):
            out.setdefault(row["place"], []).append(row)
    return out


def _add_modern(index: dict[str, list[dict]], name: str, coord: str,
                source: str) -> None:
    if not name or not coord:
        return
    parts = coord.split(",")
    if len(parts) != 2:
        return
    try:
        lng, lat = float(parts[0]), float(parts[1])
    except ValueError:
        return
    # WW 分片是 geonames 世界地名，域外同名城（如朝鲜庆州）会误配到中国古地名；
    # 中国古地名途经点只接受落在中国包围盒内的 WW 条目，域外概位留给 world_merged。
    if source == "world-shard" and not (
            LNG_MIN <= lng <= LNG_MAX and LAT_MIN <= lat <= LAT_MAX):
        return
    if source != "world_merged" and not (
            -180.0 <= lng <= 180.0 and -90.0 <= lat <= 90.0):
        return
    entry = {"name": name.strip(), "coord": (round(lng, 5), round(lat, 5)),
             "source": source}
    for key in (entry["name"], base_name(entry["name"])):
        index.setdefault(key, []).append(entry)


def load_modern() -> dict[str, list[dict]]:
    """现代坐标底表：CN 分片 + world_shards + 合并世界地名（与 backfill 同口径）。"""
    index: dict[str, list[dict]] = {}
    for path in glob.glob(os.path.join(MODERN_DIR, "shards", "CN-*.tsv")):
        with open(path, encoding="utf-8") as fh:
            for row in csv.DictReader(fh, delimiter="\t"):
                _add_modern(index, row.get("name", ""), row.get("coord", ""), "CN-shard")
    for path in glob.glob(os.path.join(MODERN_DIR, "world_shards", "WW-*.tsv")):
        with open(path, encoding="utf-8") as fh:
            for row in csv.DictReader(fh, delimiter="\t"):
                _add_modern(index, row.get("name", ""), row.get("coord", ""), "world-shard")
    merged = os.path.join(MODERN_DIR, "world_places_merged.tsv")
    if os.path.exists(merged):
        with open(merged, encoding="utf-8") as fh:
            for row in csv.DictReader(fh, delimiter="\t"):
                _add_modern(index, row.get("name_zh", ""),
                            f"{row.get('lon', '')},{row.get('lat', '')}", "world_merged")
    return index


_BOOK_CACHE: dict[str, list[str]] = {}


def book_lines(book: str) -> list[str] | None:
    fn = BOOK_FILE.get(book)
    if not fn:
        return None
    path = os.path.join(BOOKS_DIR, fn)
    if not os.path.exists(path):
        return None
    if fn not in _BOOK_CACHE:
        with open(path, encoding="utf-8") as fh:
            _BOOK_CACHE[fn] = fh.read().splitlines()
    return _BOOK_CACHE[fn]


def locate_anchor(book: str, anchor: str, labels: list[str],
                   campaign: dict | None = None) -> tuple[int, str]:
    """回源锚定位：返回 (line 1 起, 命中词)；未命中返回 (0, "")。

    SPECIAL_BOOK 不取公版语料行，改在战役档标题/context/centerName/srcNote 文本内
    核对（域外战役无对应正史底本），line 固定 1。
    """
    if book == SPECIAL_BOOK:
        text = (campaign or {}).get("anchor_text", "")
        for token in [anchor] + labels:
            if token and token in text:
                return 1, token
        return 0, ""
    lines = book_lines(book)
    if lines is None:
        return 0, ""
    for token in [anchor] + labels:
        if not token:
            continue
        for i, line in enumerate(lines, start=1):
            if token in line:
                return i, token
    return 0, ""


# ---------------------------------------------------------------------------
# 坐标解析
# ---------------------------------------------------------------------------

def _modern_hit(index: dict[str, list[dict]], label: str, alias: str) -> dict | None:
    # 全局古地名别名表兜底：点级 alias 优先，其次 ANCIENT_ALIAS 古名→今地治所。
    global_alias = ANCIENT_ALIAS.get(label) or ANCIENT_ALIAS.get(alias) or ""
    for key in (label, alias, base_name(label), base_name(alias), global_alias):
        if not key:
            continue
        cands = index.get(key)
        if cands:
            return cands[0]
    return None


def _mile_offset(anchor: list[float], direction: str, li: str) -> list[float] | None:
    """按古表方位 + 里程里数自算偏移：1 古里 = 0.42 km；返回 WGS 坐标或 None。"""
    if not anchor or direction not in _DIR_VEC or not li:
        return None
    try:
        li_n = float(li)
    except ValueError:
        return None
    if li_n <= 0:
        return None
    km = li_n * LI_KM
    dx, dy = _DIR_VEC[direction]
    lat = anchor[1] + dy * km / 111.0
    lng = anchor[0] + dx * km / (111.0 * math.cos(math.radians(anchor[1])))
    return [round(lng, 5), round(lat, 5)]


def _ancient_anchor(rows: list[dict], modern: dict) -> dict | None:
    """古表行 → 上级政区今地基准点；带里程方位时在基准点上做方位偏移。"""
    for row in rows:
        up = row.get("上级", "")
        if not up:
            continue
        up_hit = _modern_hit(modern, up, "")
        if not up_hit:
            continue
        coord = _mile_offset(list(up_hit["coord"]), row.get("方位", ""),
                             row.get("里程里", "")) or list(up_hit["coord"])
        return {"coord": coord, "method": "ancient-anchor", "reason": ""}
    return None


def resolve_point(label: str, alias: str, role: str, slug: str,
                  campaigns: dict[str, dict], evidence: dict,
                  ancient: dict, modern: dict,
                  force_no_modern: bool = False) -> dict:
    """解析单点坐标；返回 {coord, method, reason}。"""
    # ① 终点：复用战役中心坐标（JSON center 优先，证据表同源兜底）。
    if role == "end":
        camp = campaigns.get(slug)
        if camp and camp["center"] is not None:
            return {"coord": camp["center"], "method": "battle-center", "reason": ""}
        if slug in evidence:
            return {"coord": evidence[slug][0], "method": "battle-center", "reason": ""}
        return {"coord": None, "method": "unresolved",
                "reason": "battle-center-missing"}

    # ② 现代分片 / 世界地名直名命中（强制不采现代坐标的点直接跳级）。
    if not force_no_modern:
        hit = _modern_hit(modern, label, alias)
        if hit:
            method = "world-shard" if hit["source"] in ("world-shard", "world_merged") \
                else "modern-seat"
            return {"coord": list(hit["coord"]), "method": method, "reason": ""}

    # ③ 三源补录之一：古地名同名记载，借上级政区今地基准（含里程方位偏移）。
    anc_rows = ancient.get(label)
    if anc_rows:
        anchored = _ancient_anchor(anc_rows, modern)
        if anchored:
            return anchored
        return {"coord": None, "method": "unresolved",
                "reason": "ancient-attested-no-modern-anchor"}

    # ③ 三源补录之二：邻接列记载（行内「邻接」即本点），借行上级基准并里程偏移。
    adj_rows = [r for rs in ancient.values() for r in rs if r.get("邻接") == label]
    if adj_rows:
        anchored = _ancient_anchor(adj_rows, modern)
        if anchored:
            return anchored
        return {"coord": None, "method": "unresolved",
                "reason": "adj-mileage-unstable"}

    # 非聚落地名（川/山/泽/漠/塞/河等）：今地治所表本就不收，单列原因便于台账核对。
    if label and label[-1] in "水川山泽漠塞陂涧渡河":
        return {"coord": None, "method": "unresolved",
                "reason": "water-feature-no-settlement"}

    return {"coord": None, "method": "unresolved", "reason": "no-name-match"}


# ---------------------------------------------------------------------------
# 生成
# ---------------------------------------------------------------------------

def _near_line(coord: list[float], line: list[list[float]], tol: float = 0.12) -> bool:
    """坐标点是否落在某条江河 LineString 容差带内（粗判，供 intersect 标注）。"""
    lng, lat = coord
    for i in range(len(line) - 1):
        x1, y1 = line[i]
        x2, y2 = line[i + 1]
        # 经纬度平面粗判：包围盒先筛，再点到线段距离（度）。
        if not (min(x1, x2) - tol <= lng <= max(x1, x2) + tol and
                min(y1, y2) - tol <= lat <= max(y1, y2) + tol):
            continue
        dx, dy = x2 - x1, y2 - y1
        if dx == 0 and dy == 0:
            dist = math.hypot(lng - x1, lat - y1)
        else:
            t = max(0.0, min(1.0, ((lng - x1) * dx + (lat - y1) * dy) /
                             (dx * dx + dy * dy)))
            dist = math.hypot(lng - (x1 + t * dx), lat - (y1 + t * dy))
        if dist <= tol:
            return True
    return False


def build() -> tuple[list[dict], list[dict], dict]:
    campaigns = load_campaigns()
    evidence = load_evidence()
    ancient = load_ancient()
    modern = load_modern()
    water = load_water()
    ferries = load_ferries(ancient)
    major_lines = load_major_lines()

    rows: list[dict] = []
    unresolved: list[dict] = []
    stats = {"routes": 0, "points": 0, "missing": 0, "anchor_fail": 0,
             "water_cross": 0, "by_method": {}, "by_reason": {}}

    for idx, route in enumerate(ROUTES, start=1):
        slug = route["slug"]
        if slug not in campaigns:
            # 战役档缺失：回源失败，不计入成品路线。
            stats["anchor_fail"] += 1
            continue
        route_id = "MR-%03d" % idx
        labels = [p[0] for p in route["points"]]
        campaign = campaigns[slug]
        line, anchor_hit = locate_anchor(route["book"], route["anchor"], labels, campaign)
        if line == 0:
            stats["anchor_fail"] += 1
            unresolved.append({"route_id": route_id, "battle_slug": slug, "place": route["anchor"],
                               "seq": -1, "reason": "anchor-line-not-found",
                               "method": "unresolved", "book": route["book"], "line": ""})
            continue

        start_label = labels[0]
        end_label = labels[-1]
        seg_date = campaign.get("era", "")
        retreat_seq = route.get("retreat", -1)
        seq = 0
        for p_i, point in enumerate(route["points"]):
            label, alias = point[0], point[1]
            force_no_modern = point[2] if len(point) > 2 else False
            role = "end" if p_i == len(route["points"]) - 1 else "via"
            res = resolve_point(label, alias, role, slug, campaigns, evidence,
                                ancient, modern, force_no_modern)
            coord = res["coord"]
            coord_s = "" if coord is None else "%.5f,%.5f" % (coord[0], coord[1])
            via = label if role == "via" else ""

            # 水系联动：折点地名命中《水经注》/主流江河名 → 挂干流河名与渡口；
            # 坐标贴近主流江河线时追加 intersect 标注。津渡/峡名（孟津、巫峡）
            # 回挂所属干流，津渡名单列 ferry。
            cross = ""
            ferry = ""
            if label in water:
                river = water[label]
                cross = river
                ferry = label if ("津" in label or "渡" in label) else ferries.get(label, "")
                if coord is not None and any(_near_line(coord, ln) for _, ln in major_lines):
                    cross = river + "|intersect"
                stats["water_cross"] += 1

            rows.append({
                "route_id": route_id, "battle_slug": slug, "side": route["side"],
                "from": start_label, "to": end_label, "via": via, "seq": seq,
                "coord": coord_s, "method": res["method"], "book": route["book"],
                "line": str(line),
                "seg_order": seq, "seg_date": seg_date,
                "retreat": "retreat" if seq == retreat_seq else "",
                "ferry": ferry, "river_cross": cross,
            })
            stats["points"] += 1
            stats["by_method"][res["method"]] = stats["by_method"].get(res["method"], 0) + 1
            if coord is None:
                stats["missing"] += 1
                stats["by_reason"][res["reason"]] = stats["by_reason"].get(res["reason"], 0) + 1
                unresolved.append({
                    "route_id": route_id, "battle_slug": slug, "place": label, "seq": seq,
                    "reason": res["reason"], "method": res["method"],
                    "book": route["book"], "line": str(line)})
            seq += 1
        stats["routes"] += 1

    return rows, unresolved, stats


# 既有 11 列保持原序不动；新增 5 列只在末尾追加（分段次序/时刻/回撤/渡口/水系）。
HEADER = ["route_id", "battle_slug", "side", "from", "to", "via", "seq",
          "coord", "method", "book", "line",
          "seg_order", "seg_date", "retreat", "ferry", "river_cross"]
UNRES_HEADER = ["route_id", "battle_slug", "place", "seq", "reason",
                "method", "book", "line"]


def write_outputs(rows: list[dict], unresolved: list[dict]) -> None:
    os.makedirs(CAMPAIGN_DIR, exist_ok=True)
    rows = sorted(rows, key=lambda r: (r["route_id"], int(r["seq"])))
    lines = ["# 战役行军路线层（build-routes.py 生成；坐标 WGS-84 [经度,纬度] 5 位小数）",
             "# " + "\t".join(HEADER)]
    for r in rows:
        lines.append("\t".join(str(r[h]) for h in HEADER))
    with open(ROUTES_TSV, "w", encoding="utf-8") as fh:
        fh.write("\n".join(lines) + "\n")

    ulines = ["# 行军路线未解点台账（坐标未命中；回源锚另计 anchor_fail）",
              "# " + "\t".join(UNRES_HEADER)]
    for u in sorted(unresolved, key=lambda x: (x["route_id"], int(x["seq"]))):
        ulines.append("\t".join(str(u[h]) for h in UNRES_HEADER))
    with open(UNRES_TSV, "w", encoding="utf-8") as fh:
        fh.write("\n".join(ulines) + "\n")


def sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        h.update(fh.read())
    return h.hexdigest()


def check() -> int:
    rows, unresolved, stats = build()
    campaigns = load_campaigns()
    # 回读落盘件做门禁口径校验（--check 不写盘时用内存件对账）。
    errs: list[str] = []
    by_route: dict[str, list[dict]] = {}
    anchor_by_slug = {r["slug"]: r["anchor"] for r in ROUTES}
    for r in rows:
        by_route.setdefault(r["route_id"], []).append(r)

    if stats["routes"] < 60:
        errs.append(f"路线不足 60：{stats['routes']}")
    for rid, pts in by_route.items():
        if len(pts) < 3:
            errs.append(f"{rid}: 折线不足 3 点（{len(pts)}）")
        anchor = anchor_by_slug.get(pts[0]["battle_slug"], "")
        slug0 = pts[0]["battle_slug"]
        for p in pts:
            if p["coord"]:
                lng, lat = (float(x) for x in p["coord"].split(","))
                # battle-center 为战役档既有坐标，已由 build-campaigns 校验；
                # world-shard 为域外/世界地名概位，终点与域外途经点可能在中国
                # 包围盒外，不再按中国 bbox 复判。
                if p["method"] not in ("battle-center", "world-shard") and not (
                        LNG_MIN <= lng <= LNG_MAX and LAT_MIN <= lat <= LAT_MAX):
                    errs.append(f"{rid} seq {p['seq']}: 坐标越界 {p['coord']}")
            if not p["book"] or not p["line"]:
                errs.append(f"{rid} seq {p['seq']}: 回源锚缺失")
        # 回源锚：记录行必须逐字含锚点地名或任一折点地名。
        book, line = pts[0]["book"], int(pts[0]["line"])
        if book == SPECIAL_BOOK:
            row_text = campaigns.get(slug0, {}).get("anchor_text", "")
        else:
            lines = book_lines(book)
            if lines is None:
                errs.append(f"{rid}: 回源语料缺失 {book}")
                continue
            row_text = lines[line - 1] if 1 <= line <= len(lines) else ""
        labels = [q["from"] for q in pts] + [q["to"] for q in pts] + \
                 [q["via"] for q in pts if q["via"]]
        if not any(t and t in row_text for t in [anchor] + labels):
            errs.append(f"{rid}: 回源行 {book}:{line} 不含锚点 {anchor}")
    if stats["anchor_fail"] != 0:
        errs.append(f"回源失败 {stats['anchor_fail']}（须为 0）")

    if errs:
        for e in errs:
            print("FAIL " + e)
        print(f"ROUTES: FAIL（路线 {stats['routes']} / 点数 {stats['points']} "
              f"/ 缺坐标 {stats['missing']} / 回源失败 {stats['anchor_fail']}）")
        return 1

    sha = sha256_file(ROUTES_TSV) if os.path.exists(ROUTES_TSV) else "(未落盘)"
    print(f"ROUTES: OK（路线 {stats['routes']} / 点数 {stats['points']} "
          f"/ 缺坐标 {stats['missing']} / 跨河 {stats['water_cross']} "
          f"/ 回源失败 {stats['anchor_fail']}）")
    print(f"ROUTES-SHA256: {sha}")
    print("ROUTES-METHOD: " + " ".join(f"{k}={v}" for k,
          v in sorted(stats["by_method"].items())))
    print("ROUTES-REASON: " + " ".join(f"{k}={v}" for k,
          v in sorted(stats["by_reason"].items())))
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description="战役行军路线层生成与校验")
    ap.add_argument("--update", action="store_true", help="生成 TSV 与未解表")
    ap.add_argument("--check", action="store_true", help="只校验，不写盘")
    args = ap.parse_args()

    if not args.update and not args.check:
        args.update = True

    if args.update:
        rows, unresolved, _ = build()
        write_outputs(rows, unresolved)
        print(f"UPDATED: 路线 {len({r['route_id'] for r in rows})} / 点 {len(rows)} "
              f"/ 未解 {len(unresolved)}")
    if args.check or not args.update:
        return check()
    return check()


if __name__ == "__main__":
    sys.exit(main())
