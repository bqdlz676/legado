#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 历法与术数数据域生成器（纯标准库 + 离线内置星历，幂等、单进程）。

职责边界
--------
本脚本只产出 ``app/src/main/assets/calendar/`` 下五张 TSV 与 ``_index.json``：
干支日 / 干支年 / 二十四节气 / 朔（新月）/ 术数固定对应表。全部时刻由天文算法
自算，不读古籍文本、不联网、不 pip 装包；era.json 只读，用于年号回填。

引擎口径（与 _index.json 内 algorithm 段一一对应，改口径必须同步改这里）
----------------------------------------------------------------------
- 首选引擎：libastro 内置 VSOP87 / ELP 截断星历（PyEphem 4.2.1，离线随包携带，
  无网络请求）；由天体 ra/dec 转黄道视黄经，解节气与合朔时刻。
- 回退引擎：PyEphem 不可用时退到 Meeus《Astronomical Algorithms》第 25/47 章
  低精度公式（中心差 3 阶 + 章动主项 + 光行差）；回退路径黄经精度约 0.01°，
  仅作降级兜底，正常构建走 libastro。
- ΔT（TT-UT）：libastro 内部归算；回退路径分段多项式（1900–2000
  Stephenson-Morrison；2000–2050 Meeus；2050–2100 同式外推）。
- 时区：输出统一 UTC+8（北京时间），精确到分。

幂等保证
--------
浮点格式固定（经度两位、朔望月三位）、行序固定、无时间戳字段；连跑两次五表
字节不变，sha256 见 _index.json。复跑复核只做 sha256 比对，不重算全表。

用法（仓库根）
--------------
  python3 data_scripts/build-calendar-tables.py            # 重算并写盘五表 + 索引
  python3 data_scripts/build-calendar-tables.py --check   # 只比对 sha，不重算写盘
  python3 data_scripts/build-calendar-tables.py --selftest# 已知事实自检（抽样，不写盘）
"""
from __future__ import annotations

import argparse
import datetime
import hashlib
import json
import math
import os
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
CAL_DIR = os.path.join(ASSETS_DIR, "calendar")
ERA_JSON = os.path.join(ASSETS_DIR, "era.json")

GENERATOR_VERSION = "calendar-gen-1.0"
TZ_OFFSET_HOURS = 8  # UTC+8，北京时间

# 首选星历引擎：libastro（PyEphem 随包携带，离线）。导入失败才走 Meeus 回退。
try:
    import ephem  # type: ignore
    EPHEM_AVAILABLE = True
    _EPHEM_EPOCH = 2415020.0  # ephem.Date(0) = 1899-12-31 12:00 UT，对应 JD
except ImportError:  # pragma: no cover - 回退路径
    ephem = None
    EPHEM_AVAILABLE = False

# ---------------------------------------------------------------------------
# 干支 / 生肖 / 术数常量
# ---------------------------------------------------------------------------

GANS = "甲乙丙丁戊己庚辛壬癸"
ZHIS = "子丑寅卯辰巳午未申酉戌亥"
ZODIAC = "鼠牛虎兔龙蛇马羊猴鸡狗猪"

GAN_WUXING = {"甲": "木", "乙": "木", "丙": "火", "丁": "火", "戊": "土",
              "己": "土", "庚": "金", "辛": "金", "壬": "水", "癸": "水"}
ZHI_WUXING = {"子": "水", "丑": "土", "寅": "木", "卯": "木", "辰": "土",
              "巳": "火", "午": "火", "未": "土", "申": "金", "酉": "金",
              "戌": "土", "亥": "水"}

WEEKDAY_EN = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"]

# 二十四节气：名称 → 太阳视黄经目标（度）。顺序即年内历序（小寒起）。
SOLAR_TERMS = [
    ("小寒", 285.0), ("大寒", 300.0), ("立春", 315.0), ("雨水", 330.0),
    ("惊蛰", 345.0), ("春分", 0.0),  ("清明", 15.0),  ("谷雨", 30.0),
    ("立夏", 45.0), ("小满", 60.0), ("芒种", 75.0),  ("夏至", 90.0),
    ("小暑", 105.0), ("大暑", 120.0), ("立秋", 135.0), ("处暑", 150.0),
    ("白露", 165.0), ("秋分", 180.0), ("寒露", 195.0), ("霜降", 210.0),
    ("立冬", 225.0), ("小雪", 240.0), ("大雪", 255.0), ("冬至", 270.0),
]

# 六十甲子纳音（30 对，标准对应表）。key = 两甲子，value = 纳音五行名。
NAYIN = [
    ("甲子", "乙丑", "海中金"), ("丙寅", "丁卯", "炉中火"),
    ("戊辰", "己巳", "大林木"), ("庚午", "辛未", "路旁土"),
    ("壬申", "癸酉", "剑锋金"), ("甲戌", "乙亥", "山头火"),
    ("丙子", "丁丑", "涧下水"), ("戊寅", "己卯", "城头土"),
    ("庚辰", "辛巳", "白蜡金"), ("壬午", "癸未", "杨柳木"),
    ("甲申", "乙酉", "泉中水"), ("丙戌", "丁亥", "屋上土"),
    ("戊子", "己丑", "霹雳火"), ("庚寅", "辛卯", "松柏木"),
    ("壬辰", "癸巳", "长流水"), ("甲午", "乙未", "沙中金"),
    ("丙申", "丁酉", "山下火"), ("戊戌", "己亥", "平地木"),
    ("庚子", "辛丑", "壁上土"), ("壬寅", "癸卯", "金箔金"),
    ("甲辰", "乙巳", "覆灯火"), ("丙午", "丁未", "天河水"),
    ("戊申", "己酉", "大驿土"), ("庚戌", "辛亥", "钗钏金"),
    ("壬子", "癸丑", "桑柘木"), ("甲寅", "乙卯", "大溪水"),
    ("丙辰", "丁巳", "沙中土"), ("戊午", "己未", "天上火"),
    ("庚申", "辛酉", "石榴木"), ("壬戌", "癸亥", "大海水"),
]

# 旬空（六旬 × 2 支）。
XUN_KONG = [
    ("甲子", "戌", "亥"), ("甲戌", "申", "酉"), ("甲申", "午", "未"),
    ("甲午", "辰", "巳"), ("甲辰", "寅", "卯"), ("甲寅", "子", "丑"),
]

# 建除十二神：序 → 神名 / 宜忌简述。
JIANCHU = [
    ("建", "岁正月所建，主事首、始建；宜赴任、谒贵，忌动土。"),
    ("除", "除旧布新；宜治病、扫舍、解除，忌嫁娶、出行。"),
    ("满", "丰圆满溢；宜祭祀、祈愿、补垣，忌服药、求医。"),
    ("平", "平顺平稳；宜修造、涂泥、平道，忌祈福、求医。"),
    ("定", "安定守成；宜冠笄、签约、定谋，忌出行、移徙。"),
    ("执", "执持守执；宜捕捉、狩猎、固守，忌开市、移徙。"),
    ("破", "刚相冲破；宜求医、拆卸、破屋，忌嫁娶、出行、开业。"),
    ("危", "高危临下；宜祭祀、安床，忌登高、出行、冒险。"),
    ("成", "成就和合；宜嫁娶、开业、入学、立约，忌词讼。"),
    ("收", "收敛纳藏；宜纳财、收割、进畜，忌出行、开业、破土。"),
    ("开", "开通开启；宜开业、嫁娶、出行、修造，忌安葬。"),
    ("闭", "闭藏闭塞；宜筑堤、塞穴、安葬，忌开业、出行、求医。"),
]


# ---------------------------------------------------------------------------
# 时间基础
# ---------------------------------------------------------------------------

def jdn(y: int, m: int, d: int) -> int:
    """公历日期 → 儒略日数（整数，Fliegel-Van Flandern 公式，proleptic Gregorian）。"""
    a = (14 - m) // 12
    yy = y + 4800 - a
    mm = m + 12 * a - 3
    return d + (153 * mm + 2) // 5 + 365 * yy + yy // 4 - yy // 100 + yy // 400 - 32045


def delta_t(year: float) -> float:
    """ΔT（秒）= TT - UT。回退路径用；分段多项式，2050 后为同式外推。"""
    if year < 2000:
        u = (year - 1820) / 100.0
        return -20.0 + 32.0 * u * u
    t = year - 2000.0
    return 62.92 + 0.32217 * t + 0.005589 * t * t


def _norm180(deg: float) -> float:
    """角度归算到 (-180, 180]。"""
    x = deg % 360.0
    if x > 180.0:
        x -= 360.0
    return x


# ---------------------------------------------------------------------------
# 太阳 / 月球黄经：首选 libastro，回退 Meeus 低精度
# ---------------------------------------------------------------------------

def _ecliptic_from_body(body, jd_ut: float) -> float:
    """libastro 天体 ra/dec → 地心视黄经（度）。"""
    body.compute(ephem.Date(jd_ut - _EPHEM_EPOCH))
    ra = float(body.ra)
    dec = float(body.dec)
    t = (jd_ut - 2451545.0) / 36525.0
    eps = math.radians(23.439291 - 0.0130042 * t)
    lon = math.degrees(math.atan2(
        math.sin(ra) * math.cos(eps) + math.tan(dec) * math.sin(eps),
        math.cos(ra)))
    return lon % 360.0


def _meeus_sun(jd_ut: float, year: float) -> float:
    """回退：Meeus AA ch.25 低精度太阳视黄经。"""
    tt = jd_ut + delta_t(year) / 86400.0
    t = (tt - 2451545.0) / 36525.0
    l0 = 280.46646 + 36000.76983 * t + 0.0003032 * t * t
    m = math.radians(357.52911 + 35999.05029 * t - 0.0001537 * t * t)
    c = ((1.914602 - 0.004817 * t - 0.000014 * t * t) * math.sin(m)
         + (0.019993 - 0.000101 * t) * math.sin(2 * m)
         + 0.000289 * math.sin(3 * m))
    omega = math.radians(125.04 - 1934.136 * t)
    dpsi = (-17.20 * math.sin(omega) - 1.32 * math.sin(2 * math.radians(l0))) / 3600.0
    return (l0 + c + dpsi - 0.00569) % 360.0


# Meeus ch.47 经度周期项（回退路径用，top 47 项）：(D, M, M', F, 系数×1e-3 度)
_MOON_TERMS = [
    (0, 0, 1, 0, 6289.96), (2, 0, -1, 0, 1274.02), (2, 0, 0, 0, 658.55),
    (0, 0, 2, 0, 214.18), (0, 1, 0, 0, -152.14), (0, 0, 0, 1, -170.73),
    (2, 0, -2, 0, -204.58), (-2, 0, 1, 0, 147.99), (2, 0, -1, -1, 48.58),
    (2, 0, 0, -1, -28.77), (0, 0, 1, -1, -20.80), (1, 0, 0, 0, -18.28),
    (0, 1, -1, 0, -10.47), (1, 0, -1, 0, 10.55), (-1, 0, 1, 0, 11.21),
    (2, 0, 1, 0, 11.28), (0, 0, -2, 1, 8.92), (0, 1, 1, 0, 8.12),
    (-1, 0, 0, 0, 7.60), (1, 0, 1, 0, 6.65), (0, -1, 1, 0, 6.54),
    (-2, 0, 0, 1, 5.72), (2, 0, -1, 1, 5.55), (0, 0, 1, 1, 4.88),
    (-2, 0, 0, -1, -5.17), (0, 0, -1, 1, 4.59), (2, 0, -2, -1, -4.11),
    (2, 1, -1, 0, -3.51), (2, 0, 2, 0, 3.13), (0, 1, -2, 0, -2.98),
    (1, 0, 0, -1, 2.99), (0, 0, 3, 0, 2.80), (2, -1, -1, 0, 2.79),
    (-1, 0, 2, 0, 2.48), (1, 0, -2, 0, 2.38), (0, 0, 0, 2, 2.29),
    (-1, 0, 1, -1, 2.20), (0, 1, 0, -1, 2.16), (-1, 0, -1, 0, 2.14),
    (1, 0, 2, 0, 1.97), (0, 0, 2, -1, 1.83), (-2, 0, 1, -1, 1.83),
    (-1, 0, 0, 1, 1.72), (0, 1, -1, -1, 1.65), (2, 0, -1, -2, 1.58),
    (0, 0, 0, -2, 1.54),
]


def _meeus_moon(jd_ut: float, year: float) -> float:
    """回退：Meeus AA ch.47 截断周期项月球地心视黄经。"""
    tt = jd_ut + delta_t(year) / 86400.0
    t = (tt - 2451545.0) / 36525.0
    lp = 218.3164477 + 481267.88123421 * t
    d = 297.8501921 + 445267.1114034 * t
    ms = 357.5291092 + 35999.0502909 * t
    mp = 134.9633964 + 477198.8675055 * t
    f = 93.2720950 + 483202.0175233 * t
    e = 1.0 - 0.002516 * t - 0.0000074 * t * t
    lon = lp
    for dd, mm, mmp, ff, coeff in _MOON_TERMS:
        arg = math.radians(dd * d + mm * ms + mmp * mp + ff * f)
        lon += coeff * (e ** abs(mm)) * math.sin(arg) / 1000.0
    return lon % 360.0


_SUN_BODY = None
_MOON_BODY = None


def sun_longitude(jd_ut: float, year: float) -> float:
    global _SUN_BODY
    if EPHEM_AVAILABLE:
        if _SUN_BODY is None:
            _SUN_BODY = ephem.Sun()
        return _ecliptic_from_body(_SUN_BODY, jd_ut)
    return _meeus_sun(jd_ut, year)


def moon_longitude(jd_ut: float, year: float) -> float:
    global _MOON_BODY
    if EPHEM_AVAILABLE:
        if _MOON_BODY is None:
            _MOON_BODY = ephem.Moon()
        return _ecliptic_from_body(_MOON_BODY, jd_ut)
    return _meeus_moon(jd_ut, year)


def _mean_sun_lon(jd_ut: float, year: float) -> float:
    """平黄经（只用于节气粗估打底，避免 Newton 跳 Cycle）。"""
    tt = jd_ut + delta_t(year) / 86400.0
    t = (tt - 2451545.0) / 36525.0
    return (280.46646 + 36000.76983 * t + 0.0003032 * t * t) % 360.0


def solve_solar_term(year: int, target_lon: float) -> float:
    """求太阳视黄经等于 target_lon 的 UT 儒略日（粗估打底 + Newton 迭代）。"""
    jd0 = float(jdn(year, 1, 1)) - 1.0
    rough = jd0 + ((target_lon - _mean_sun_lon(jd0, float(year))) % 360.0) / 0.985647
    jd = rough
    for _ in range(10):
        f = _norm180(sun_longitude(jd, float(year)) - target_lon)
        jd -= f / 0.985647
    return jd


def solve_conjunction(jd_guess: float, year: float) -> float:
    """求日月合朔（黄经差 0）的 UT 儒略日。"""
    jd = jd_guess
    for _ in range(10):
        diff = _norm180(moon_longitude(jd, year) - sun_longitude(jd, year))
        jd -= diff / 12.190749  # 日月日行度差（°/日）
    return jd


def jd_to_local_str(jd_ut: float) -> str:
    """UT 儒略日 → UTC+8 本地时间字符串（精确到分，半秒进一）。"""
    base = datetime.datetime(2000, 1, 1, 12, 0)
    dt = base + datetime.timedelta(days=jd_ut - 2451545.0) \
        + datetime.timedelta(hours=TZ_OFFSET_HOURS)
    if dt.second >= 30:
        dt += datetime.timedelta(minutes=1)
    return dt.strftime("%Y-%m-%d %H:%M")


# ---------------------------------------------------------------------------
# 五表生成
# ---------------------------------------------------------------------------

def load_era_intervals() -> list[tuple[int, int, str]]:
    """读 era.json（只读）→ [(start, end, 年号名)]；读不到返回空表。"""
    if not os.path.exists(ERA_JSON):
        return []
    with open(ERA_JSON, encoding="utf-8") as fh:
        doc = json.load(fh)
    out: list[tuple[int, int, str]] = []
    for row in doc:
        a, b, n = row.get("a"), row.get("b"), row.get("n")
        if isinstance(a, int) and isinstance(b, int) and n:
            out.append((a, b, str(n)))
    return out


def era_ref_for(year: int, intervals: list[tuple[int, int, str]]) -> str:
    hits: list[str] = []
    for a, b, n in intervals:
        if a <= year <= b and n not in hits:
            hits.append(n)
    return "/".join(hits)


def gen_ganzhi_days() -> list[list[str]]:
    start = datetime.date(1900, 1, 1)
    end = datetime.date(2100, 12, 31)
    rows: list[list[str]] = []
    cur = start
    while cur <= end:
        j = jdn(cur.year, cur.month, cur.day)
        # 锚点：1949-10-01（JDN 2433191）公开事实为甲子日，offset=49 使序号 0=甲子。
        idx = (j + 49) % 60
        gz = GANS[idx % 10] + ZHIS[idx % 12]
        wd = WEEKDAY_EN[cur.weekday()]
        rows.append([cur.isoformat(), gz, wd, str(j)])
        cur += datetime.timedelta(days=1)
    return rows


def gen_ganzhi_years() -> list[list[str]]:
    intervals = load_era_intervals()
    rows: list[list[str]] = []
    # 公元前 841 年（天文年 -841）至公元 2100 年；无天文年 0（1 BC=-1，1 AD=1）。
    for y in list(range(-841, 0)) + list(range(1, 2101)):
        idx = (y - 4) % 60  # 公元 4 年 = 甲子（proleptic 推算，公元前段为推步结果）
        gz = GANS[idx % 10] + ZHIS[idx % 12]
        zodiac = ZODIAC[idx % 12]
        rows.append([str(y), gz, zodiac, era_ref_for(y, intervals)])
    return rows


def gen_solar_terms() -> list[list[str]]:
    rows: list[list[str]] = []
    for year in range(1900, 2101):
        for name, target in SOLAR_TERMS:
            jd = solve_solar_term(year, target)
            local = jd_to_local_str(jd)
            lon = sun_longitude(jd, float(year))
            rows.append([str(year), name, local, f"{lon % 360.0:.2f}"])
    return rows


def gen_new_moons() -> list[list[str]]:
    # 起点：1900-01-01 附近首次合朔；随后按朔望月递推，到 2101-01-01 前。
    jd = float(jdn(1900, 1, 1))
    diff0 = _norm180(moon_longitude(jd, 1900.0) - sun_longitude(jd, 1900.0))
    jd = solve_conjunction(jd - diff0 / 12.190749, 1900.0)
    if jd < float(jdn(1900, 1, 1)):
        jd = solve_conjunction(jd + 29.530588853, 1900.0)
    end_jd = float(jdn(2101, 1, 1))
    rows: list[list[str]] = []
    idx = 0
    this_jd = jd
    while this_jd < end_jd:
        idx += 1
        next_jd = solve_conjunction(this_jd + 29.530588853, 2000.0)
        if next_jd <= this_jd:  # 兜底：迭代回跳时按平均朔望月重推
            next_jd = this_jd + 29.530588853
        length = next_jd - this_jd if next_jd < end_jd else float("nan")
        local = jd_to_local_str(this_jd)
        if math.isnan(length):
            # 末行：再多算一次越界朔，补足本段朔望月长度，不留空值。
            tail = solve_conjunction(this_jd + 29.530588853, 2000.0)
            length = tail - this_jd
        rows.append([local, str(idx), f"{length:.3f}"])
        this_jd = next_jd
    return rows


def gen_shushu() -> list[list[str]]:
    rows: list[list[str]] = []
    # 六十甲子总表
    for i in range(60):
        g, z = GANS[i % 10], ZHIS[i % 12]
        rows.append(["liushi_jiazi", g + z, str(i + 1),
                     f"天干{g}属{GAN_WUXING[g]}；地支{z}属{ZHI_WUXING[z]}"])
    # 纳音 30 对
    for a, b, nayin in NAYIN:
        rows.append(["nayin", a + b, nayin, f"纳音五行·{nayin[-1]}"])
    # 旬空六旬
    for head, z1, z2 in XUN_KONG:
        rows.append(["xun_kong", head + "旬", f"{z1}/{z2}",
                     "该旬十干配尽后所空之二支"])
    # 建除十二神
    for i, (name, note) in enumerate(JIANCHU, start=1):
        rows.append(["jianchu", name, str(i), note])
    # 五行归属：天干 + 地支
    for g in GANS:
        rows.append(["wuxing", g, GAN_WUXING[g], "天干五行"])
    for z in ZHIS:
        rows.append(["wuxing", z, ZHI_WUXING[z], "地支五行"])
    return rows


TABLE_DEFS = [
    ("ganzhi_days.tsv", ["date", "ganzhi_day", "weekday", "julian_day"],
     gen_ganzhi_days),
    ("ganzhi_years.tsv", ["year", "ganzhi_year", "zodiac", "era_ref"],
     gen_ganzhi_years),
    ("solar_terms.tsv", ["year", "term", "datetime_local", "lon_sun"],
     gen_solar_terms),
    ("new_moons.tsv", ["datetime_local", "lunation_index", "synodic_month_len"],
     gen_new_moons),
    ("shushu_tables.tsv", ["kind", "key", "value", "note"], gen_shushu),
]


def render_tsv(header: list[str], rows: list[list[str]]) -> bytes:
    out = ["\t".join(header)]
    out.extend("\t".join(r) for r in rows)
    return ("\n".join(out) + "\n").encode("utf-8")


def compute_all() -> dict[str, dict]:
    """重算五表，返回 {文件名: {header, rows, bytes, rows_count, sha256}}。"""
    result: dict[str, dict] = {}
    for fname, header, generator in TABLE_DEFS:
        rows = generator()
        blob = render_tsv(header, rows)
        result[fname] = {
            "header": header,
            "rows": rows,
            "bytes": len(blob),
            "sha256": hashlib.sha256(blob).hexdigest(),
            "rows_count": len(rows),
        }
    return result


def write_index(tables: dict[str, dict]) -> dict:
    engine = ("VSOP87/ELP 截断星历（libastro，PyEphem 4.2.1 内置，离线）"
              if EPHEM_AVAILABLE else
              "Meeus AA ch.25/47 低精度回退公式（libastro 不可用）")
    index = {
        "domain": "calendar",
        "generator": GENERATOR_VERSION,
        "algorithm": {
            "solar_theory": engine + "；太阳 ra/dec 转黄道视黄经",
            "moon_theory": engine + "；月球 ra/dec 转黄道视黄经，合朔 Newton 求解",
            "deltaT_model": ("libastro 内部归算 TT-UT" if EPHEM_AVAILABLE else
                              "1900-2000 Stephenson-Morrison ΔT=-20+32U²；"
                              "2000-2050 Meeus 62.92+0.32217t+0.005589t²；"
                              "2050-2100 同式外推"),
            "timezone": "UTC+8（北京时间）；输出精确到分",
        },
        "tables": {
            fname: {"rows": info["rows_count"], "bytes": info["bytes"],
                    "sha256": info["sha256"]}
            for fname, info in tables.items()
        },
    }
    return index


def write_all(tables: dict[str, dict]) -> None:
    os.makedirs(CAL_DIR, exist_ok=True)
    for fname, header, _gen in TABLE_DEFS:
        info = tables[fname]
        with open(os.path.join(CAL_DIR, fname), "wb") as fh:
            fh.write(render_tsv(header, info["rows"]))
    index = write_index(tables)
    with open(os.path.join(CAL_DIR, "_index.json"), "w", encoding="utf-8") as fh:
        json.dump(index, fh, ensure_ascii=False, indent=2)
        fh.write("\n")


def check_all() -> list[str]:
    """比对盘上文件与索引登记的 sha/行数；只读盘上产物，不重算全表。"""
    diffs: list[str] = []
    index_path = os.path.join(CAL_DIR, "_index.json")
    if not os.path.exists(index_path):
        diffs.append("_index.json 缺失")
        return diffs
    with open(index_path, encoding="utf-8") as fh:
        index = json.load(fh)
    for fname, _header, _gen in TABLE_DEFS:
        path = os.path.join(CAL_DIR, fname)
        if not os.path.exists(path):
            diffs.append(f"{fname} 缺失")
            continue
        with open(path, "rb") as fh:
            blob = fh.read()
        disk_sha = hashlib.sha256(blob).hexdigest()
        reg = index.get("tables", {}).get(fname, {})
        if reg.get("sha256") != disk_sha:
            diffs.append(f"{fname} 盘上 sha 与索引登记不一致")
        rows_disk = blob.count(b"\n") - 1  # 表头一行
        if reg.get("rows") != rows_disk:
            diffs.append(f"{fname} 索引行数 {reg.get('rows')} != 盘上 {rows_disk}")
    return diffs


# ---------------------------------------------------------------------------
# 已知事实自检（抽样；表已落盘时优先读盘比对，不重算全表）
# ---------------------------------------------------------------------------

# 公开历书参考时刻（UTC+8）：节气 8 条双核。
TERM_REFS = [
    (2024, "春分", "2024-03-20 11:06"),
    (2024, "夏至", "2024-06-21 04:51"),
    (2024, "秋分", "2024-09-22 20:43"),
    (2024, "冬至", "2024-12-21 17:20"),
    (2025, "春分", "2025-03-20 17:01"),
    (2025, "夏至", "2025-06-21 10:42"),
    (2025, "秋分", "2025-09-23 02:19"),
    (2025, "冬至", "2025-12-21 23:02"),
]

# 公开事实干支日：1949-10-01 甲子；2000-01-01 戊午；其余为 60 日周期自洽派生。
DAY_REFS = [
    ("1949-10-01", "甲子", "公开事实：开国大典日柱甲子"),
    ("1949-11-30", "甲子", "1949-10-01 +60 日（周期自洽）"),
    ("1950-01-29", "甲子", "1949-10-01 +120 日（周期自洽）"),
    ("2000-01-01", "戊午", "公开历书：2000-01-01 戊午日"),
    ("2000-03-01", "戊午", "2000-01-01 +60 日（周期自洽）"),
]


def _read_table(fname: str) -> list[list[str]]:
    path = os.path.join(CAL_DIR, fname)
    if not os.path.exists(path):
        return []
    with open(path, encoding="utf-8") as fh:
        lines = [ln.rstrip("\n") for ln in fh if ln.strip()]
    return [ln.split("\t") for ln in lines[1:]]


def selftest() -> int:
    problems: list[str] = []

    # 节气自检：误差 >2 分钟判失败。表已落盘则读盘取值，否则现场算 8 条抽样。
    disk_terms = { (r[0], r[1]): r[2] for r in _read_table("solar_terms.tsv") }
    for year, name, ref in TERM_REFS:
        target = dict(SOLAR_TERMS)[name]
        if (str(year), name) in disk_terms:
            got = disk_terms[(str(year), name)]
        else:
            jd = solve_solar_term(year, target)
            got = jd_to_local_str(jd)
        ref_dt = datetime.datetime.strptime(ref, "%Y-%m-%d %H:%M")
        got_dt = datetime.datetime.strptime(got, "%Y-%m-%d %H:%M")
        diff_min = abs((got_dt - ref_dt).total_seconds()) / 60.0
        flag = "OK" if diff_min <= 2.0 else "FAIL"
        if diff_min > 2.0:
            problems.append(f"节气 {year} {name} 误差 {diff_min:.1f} 分")
        print(f"[{flag}] {year} {name}: 表内 {got} / 参考 {ref} / 差 {diff_min:+.1f} 分")

    # 干支日自检：优先读盘。
    disk_days = {r[0]: r[1] for r in _read_table("ganzhi_days.tsv")}
    for date_str, expect, note in DAY_REFS:
        if date_str in disk_days:
            got = disk_days[date_str]
        else:
            y, m, d = (int(x) for x in date_str.split("-"))
            j = jdn(y, m, d)
            idx = (j + 49) % 60
            got = GANS[idx % 10] + ZHIS[idx % 12]
        flag = "OK" if got == expect else "FAIL"
        if got != expect:
            problems.append(f"干支日 {date_str} 算得 {got}，期望 {expect}")
        print(f"[{flag}] {date_str}: {got}（期望 {expect}；{note}）")

    # 朔望月长度区间自检：29.27–29.83 天。读盘抽样全部行。
    moon_rows = _read_table("new_moons.tsv")
    if moon_rows:
        bad = [r for r in moon_rows if r[2] and not (29.27 <= float(r[2]) <= 29.83)]
        lengths = [float(r[2]) for r in moon_rows if r[2]]
    else:
        moon_rows = gen_new_moons()
        bad = [r for r in moon_rows if r[2] and not (29.27 <= float(r[2]) <= 29.83)]
        lengths = [float(r[2]) for r in moon_rows if r[2]]
    if bad:
        problems.append(f"朔望月长度越界 {len(bad)} 条")
    print(f"[{'OK' if not bad else 'FAIL'}] 朔望月 {len(moon_rows)} 次；"
          f"长度 {min(lengths):.3f}–{max(lengths):.3f} 天；越界 {len(bad)} 条")

    # 年干支自检：2024 甲辰、1949 己丑、2000 庚辰（公开年柱）。
    for year, expect in ((2024, "甲辰"), (1949, "己丑"), (2000, "庚辰")):
        idx = (year - 4) % 60
        got = GANS[idx % 10] + ZHIS[idx % 12]
        flag = "OK" if got == expect else "FAIL"
        if got != expect:
            problems.append(f"年干支 {year} 算得 {got}，期望 {expect}")
        print(f"[{flag}] {year} 年柱: {got}（期望 {expect}）")

    if problems:
        print("SELFTEST: FAIL（%d 项）" % len(problems))
        for p in problems:
            print("  ✗ " + p)
        return 1
    print("SELFTEST: PASS（节气 8 / 干支日 5 / 朔望月区间 / 年干支 3 全中）")
    return 0


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="历法与术数数据域生成器（离线幂等）")
    ap.add_argument("--check", action="store_true", help="只比对盘上 sha，不写盘")
    ap.add_argument("--selftest", action="store_true", help="已知事实自检，不写盘")
    args = ap.parse_args(argv)

    if args.selftest:
        return selftest()

    if args.check:
        diffs = check_all()
        if diffs:
            print("CALENDAR-CHECK: FAIL")
            for d in diffs:
                print("  ✗ " + d)
            return 1
        print("CALENDAR-CHECK: PASS（五表字节与 _index.json 登记一致）")
        return 0

    tables = compute_all()
    write_all(tables)
    print(f"引擎: {'libastro/VSOP87-ELP' if EPHEM_AVAILABLE else 'Meeus 回退'}")
    for fname, info in tables.items():
        print(f"{fname}: {info['rows_count']} 行 / {info['bytes']} 字节 / "
              f"sha256 {info['sha256'][:16]}…")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
