#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · D-14 相对论卫星数据层 R2 构建与校验（纯标准库、幂等、--update/--check）。

为什么:
  用户令「给地球仪搞一个卫星，好研究相对论，点那个卫星就能形象的演化出相对论」。
  R1 只落了六星骨架；本件按 D-14 规格补成「能拉滑杆、能看双钟、能复算」的数据：
  六星轨道六根数 + 三分量钟差 + 半径比；400–42000 km 滑块扫描曲线与交叉高度；
  过境可见性几何样例；derivation/lab 每条公式带 inputs/output/tolerance 可复算链路。
  全部数值由物理公式离线推算，文献数字仅用于核对，不抄文献反推。

适用:
  python3 data_scripts/build-relativity.py            校验后重算并写出数据包 + 清单
  python3 data_scripts/build-relativity.py --check    只校验、比对磁盘清单（门禁口径）

红线:
  纯标准库；不联网；不碰 Kotlin；不本地编译；不做 git 写；常数集中在本文件顶部。
  圆轨道偏心率项为 0 并注明；算不出的量给 null，不以估算凑数。
"""

from __future__ import annotations

import argparse
import hashlib
import json
import math
import os
import sys
from datetime import date

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
REL_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "topics", "relativity")

# ---------- 常数区（集中一处，禁止散落到数据行；均为物理常数 / WGS84 公开参数）----------
C = 299792458.0                      # 真空光速 m/s
GM = 3.986004418e14                  # 地球引力常数 μ=GM，m^3/s^2（WGS84）
R_EQUATOR_KM = 6378.137              # WGS84 赤道半径 km（钟差/锚点比例用）
R_SPHERE_KM = 6371.0                 # 过境几何口径球面平均半径 km（pass_geometry 专用）
OMEGA_E = 7.2921159e-5               # 地球自转角速度 rad/s
WGS84_F = 1.0 / 298.257223563        # WGS84 扁率
SECONDS_PER_DAY = 86400.0
GPS_LITERATURE_US_PER_DAY = 38.5      # Ashby/NIST 公开口径 GPS 净日差 μs/日，仅对照

# 派生日期单点常量：--date 参数 > 环境变量 LEGADO_DATA_DATE > 今天；
# 不在代码里写死日历日。轨道历元 epoch 由派生日期派生，不再独立烘焙。
DERIVATION_DATE = date.today().isoformat()
EPOCH_ISO = f"{DERIVATION_DATE}T00:00:00Z"


def _resolve_derivation_date(cli_date: str | None) -> str:
    """解析派生日期并校验 ISO YYYY-MM-DD；非法输入硬报错退出码 2，不用默认值静默顶替。"""
    raw = (cli_date or os.environ.get("LEGADO_DATA_DATE") or "").strip()
    if not raw:
        raw = date.today().isoformat()
    try:
        date.fromisoformat(raw)
    except ValueError:
        print(f"RELATIVITY: FAIL 派生日期非法 {raw!r}，需 YYYY-MM-DD", file=sys.stderr)
        sys.exit(2)
    return raw


# 自测站点（仅算法对照，不做默认观察者；真实站点由 app 运行期取用户位置传入）
SELF_TEST_STATIONS = [
    {"id": "beijing", "name": "北京（自测）", "latDeg": 39.9, "lngDeg": 116.4},
    {"id": "equator", "name": "赤道原点（自测）", "latDeg": 0.0, "lngDeg": 0.0},
    {"id": "sydney", "name": "悉尼（自测）", "latDeg": -33.9, "lngDeg": 151.2},
]
PASS_THRESHOLDS = {"minElevationDeg": 10.0, "sampleStepSec": 10, "minDurationSec": 60}

# 首批六颗：id/中文名/英文名/类型/标称高度 km/偏心率/轨道倾角 deg/NORAD 编号(可空)/出处/置信度/生命周期
# norad_or_catalog 只登记有把握的公开编号；未绑定具体星的一律 null，不编造目录号。
SATELLITE_DEFS = [
    dict(id="iss", name="国际空间站", nameEn="ISS", type="iss", altitudeKm=400.0,
         e=0.0, iDeg=51.6, norad="25544",
         source="S3 NASA ISS 公开轨道参数", confidence="high",
         lifecycle="1998 年起建站、2000 年常驻，现役低轨空间站"),
    dict(id="gps", name="GPS 导航星", nameEn="GPS MEO", type="gps", altitudeKm=20200.0,
         e=0.0, iDeg=55.0, norad=None,
         source="S1 Ashby 2003；S2 NIST；标称 MEO 轨道", confidence="high",
         lifecycle="1995 年全面运行，现役 MEO 导航星座"),
    dict(id="beidou_geo", name="北斗 GEO 星", nameEn="BeiDou GEO", type="beidou",
         altitudeKm=35786.0, e=0.0, iDeg=0.0, norad=None,
         source="S4 北斗官方公开轨道口径", confidence="medium",
         lifecycle="BDS-3 GEO 星，现役地球同步轨道"),
    dict(id="beidou_igso", name="北斗 IGSO 星", nameEn="BeiDou IGSO", type="beidou",
         altitudeKm=35786.0, e=0.0, iDeg=55.0, norad=None,
         source="S4 北斗官方公开轨道口径", confidence="medium",
         lifecycle="BDS-3 IGSO 星，现役倾斜同步轨道"),
    dict(id="galileo", name="伽利略导航星", nameEn="Galileo MEO", type="galileo",
         altitudeKm=23222.0, e=0.0, iDeg=56.0, norad=None,
         source="S5 ESA 公开星座口径", confidence="medium",
         lifecycle="2016 初始服务、2020 全球运行，现役 MEO 导航星座"),
    dict(id="tiangong", name="天宫空间站", nameEn="Tiangong CSS", type="tiangong",
         altitudeKm=390.0, e=0.0, iDeg=41.58, norad=None,
         source="S6 中国载人航天公开轨道口径", confidence="high",
         lifecycle="2021 年核心舱入轨，现役低轨空间站"),
]


# ---------- 物理计算（全部离线、公式可复算）----------

def orbit_from_altitude(alt_km: float, r_earth_km: float = R_EQUATOR_KM) -> tuple[float, float, float]:
    """圆轨道：地心距 r(m)、速度 v(m/s)、周期 T(s)。"""
    r_m = (r_earth_km + alt_km) * 1000.0
    v = math.sqrt(GM / r_m)
    period_s = 2.0 * math.pi * math.sqrt(r_m ** 3 / GM)
    return r_m, v, period_s


def clock_effects(r_m: float, v: float, e: float,
                  r_earth_m: float = R_EQUATOR_KM * 1000.0) -> tuple[float, float, float, float]:
    """返回 (狭义, 广义, 偏心项幅度, 净差)，单位 μs/日。

    狭义：dτ/dt ≈ 1 − v²/2c²，动钟变慢，取负。
    广义：ΔU/c²，ΔU=GM(1/R⊕−1/r)，势升高钟变快，取正。
    偏心项：椭圆轨道周期起伏幅度 2ev/c²（分数频率），圆轨道 e=0 → 0。
    """
    sr = -(v * v) / (2.0 * C * C) * SECONDS_PER_DAY * 1e6
    gr = GM * (1.0 / r_earth_m - 1.0 / r_m) / (C * C) * SECONDS_PER_DAY * 1e6
    ecc = 2.0 * e * v / (C * C) * SECONDS_PER_DAY * 1e6
    return sr, gr, ecc, sr + gr + ecc


def subsat_track(r_m: float, period_s: float, inc_deg: float, n_points: int = 120) -> list[dict]:
    """一个周期内等时间步星下点（WGS84 球面近似），含连续经度 unwrapLng。"""
    inc = math.radians(inc_deg)
    n = math.sqrt(GM / r_m ** 3)
    pts: list[dict] = []
    unwrap_offset = 0.0
    prev_lng: float | None = None
    for k in range(n_points):
        t = period_s * k / n_points
        u = n * t
        x = r_m * math.cos(u)
        y0 = r_m * math.sin(u)
        y = y0 * math.cos(inc)
        z = y0 * math.sin(inc)
        lat = math.degrees(math.asin(max(-1.0, min(1.0, z / r_m))))
        lng_raw = math.degrees(math.atan2(y, x)) - math.degrees(OMEGA_E * t)
        if prev_lng is not None:
            d = lng_raw - prev_lng
            if d > 180.0:
                unwrap_offset -= 360.0
            elif d < -180.0:
                unwrap_offset += 360.0
        unwrap_lng = lng_raw + unwrap_offset
        pts.append({"tOffsetSec": round(t, 3), "lat": round(lat, 6),
                    "lng": round(lng_raw, 6), "unwrapLng": round(unwrap_lng, 6)})
        prev_lng = lng_raw
    return pts


def footprint(r_m: float) -> tuple[float, float]:
    """可见性圈：中央角 ρ=acos(R⊕/r)，地面弧长半径 km = R⊕·ρ。"""
    R_m = R_EQUATOR_KM * 1000.0
    rho = math.acos(max(-1.0, min(1.0, R_m / r_m)))
    return R_EQUATOR_KM * rho, rho


def _sat_ecef(r_m: float, period_s: float, inc_deg: float, t: float) -> tuple[float, float, float]:
    n = math.sqrt(GM / r_m ** 3)
    inc = math.radians(inc_deg)
    u = n * t
    x = r_m * math.cos(u)
    y0 = r_m * math.sin(u)
    y = y0 * math.cos(inc)
    z = y0 * math.sin(inc)
    theta = OMEGA_E * t  # ECI→ECEF 绕 z 轴逆转
    x_e = x * math.cos(theta) + y * math.sin(theta)
    y_e = -x * math.sin(theta) + y * math.cos(theta)
    return x_e, y_e, z


def enu_az_el(sat_ecef: tuple[float, float, float], station: dict,
              r_earth_m: float = R_EQUATOR_KM * 1000.0) -> tuple[float, float, float]:
    """本地 ENU 坐标解算方位角 az(deg, 北 0 顺时针)、仰角 el(deg)、斜距(m)。"""
    phi = math.radians(station["latDeg"])
    lam = math.radians(station["lngDeg"])
    s0 = (r_earth_m * math.cos(phi) * math.cos(lam),
          r_earth_m * math.cos(phi) * math.sin(lam), r_earth_m * math.sin(phi))
    dx, dy, dz = sat_ecef[0] - s0[0], sat_ecef[1] - s0[1], sat_ecef[2] - s0[2]
    E = -math.sin(lam) * dx + math.cos(lam) * dy
    N = (-math.sin(phi) * math.cos(lam) * dx - math.sin(phi) * math.sin(lam) * dy
         + math.cos(phi) * dz)
    U = (math.cos(phi) * math.cos(lam) * dx + math.cos(phi) * math.sin(lam) * dy
         + math.sin(phi) * dz)
    el = math.degrees(math.atan2(U, math.hypot(E, N)))
    az = math.degrees(math.atan2(E, N)) % 360.0
    return az, el, math.sqrt(dx * dx + dy * dy + dz * dz)


def spherical_az_el(lat_s: float, lng_s: float, station: dict, r_m: float) -> tuple[float, float]:
    """独立球面三角公式（用于与 ENU 互证，误差 <0.1°）。"""
    phi = math.radians(station["latDeg"])
    lam = math.radians(station["lngDeg"])
    phi_s = math.radians(lat_s)
    dlam = math.radians(lng_s - station["lngDeg"])
    cos_sig = (math.sin(phi_s) * math.sin(phi)
               + math.cos(phi_s) * math.cos(phi) * math.cos(dlam))
    cos_sig = max(-1.0, min(1.0, cos_sig))
    R_m = R_EQUATOR_KM * 1000.0
    sin_el = (r_m * cos_sig - R_m) / math.sqrt(r_m * r_m + R_m * R_m - 2 * r_m * R_m * cos_sig)
    el = math.degrees(math.asin(max(-1.0, min(1.0, sin_el))))
    az = math.degrees(math.atan2(
        math.sin(dlam) * math.cos(phi_s),
        math.cos(phi) * math.sin(phi_s) - math.sin(phi) * math.cos(phi_s) * math.cos(dlam))) % 360.0
    return az, el


def visibility_windows(r_m: float, period_s: float, inc_deg: float) -> dict[str, list[dict]]:
    """一个周期内各自测站过境窗口；无窗口给空数组。判据 el≥阈值且持续≥最小时长。"""
    step = PASS_THRESHOLDS["sampleStepSec"]
    min_el = PASS_THRESHOLDS["minElevationDeg"]
    min_dur = PASS_THRESHOLDS["minDurationSec"]
    out: dict[str, list[dict]] = {st["id"]: [] for st in SELF_TEST_STATIONS}
    n_samples = int(period_s // step) + 1
    for st in SELF_TEST_STATIONS:
        visible: list[int] = []
        max_el = -90.0
        for k in range(n_samples):
            t = min(period_s, k * step)
            _, el, _ = enu_az_el(_sat_ecef(r_m, period_s, inc_deg, t), st)
            if el >= min_el:
                visible.append(k)
                max_el = max(max_el, el)
        if not visible:
            continue
        runs: list[list[int]] = []
        start = prev = visible[0]
        for k in visible[1:]:
            if k == prev + 1:
                prev = k
            else:
                runs.append([start, prev])
                start = prev = k
        runs.append([start, prev])
        for a, b in runs:
            dur = (b - a) * step
            if dur >= min_dur:
                out[st["id"]].append({
                    "startSec": round(a * step, 1), "endSec": round(b * step, 1),
                    "maxElDeg": round(max_el, 2)})
    return out


# ---------- A. 六星数据包（轨道六根数 + 三分量钟差 + 半径比）----------

def build_satellite(defn: dict) -> dict:
    r_m, v, period_s = orbit_from_altitude(defn["altitudeKm"])
    sr, gr, ecc, net = clock_effects(r_m, v, defn["e"])
    a_km = r_m / 1000.0
    perigee_km = a_km * (1.0 - defn["e"]) - R_EQUATOR_KM
    apogee_km = a_km * (1.0 + defn["e"]) - R_EQUATOR_KM
    orbit = {
        "a_km": round(a_km, 3),
        "e": defn["e"],
        "i_deg": defn["iDeg"],
        "raan_deg": 0.0,
        "argp_deg": 0.0,
        "M0_deg": 0.0,
        "epoch": EPOCH_ISO,
    }
    altitude = {
        "perigee_km": round(perigee_km, 3),
        "apogee_km": round(apogee_km, 3),
        "mean_km": defn["altitudeKm"],
    }
    clock = {
        "sr_us_per_day": round(sr, 4),
        "gr_us_per_day": round(gr, 4),
        "ecc_term_us_per_day": round(ecc, 4),
        "net_us_per_day": round(net, 4),
    }
    return {
        "id": defn["id"],
        "name": defn["name"],
        "nameEn": defn["nameEn"],
        "type": defn["type"],
        "norad_or_catalog": defn["norad"],
        "orbit": orbit,
        "altitude_km": altitude,
        "period_min": round(period_s / 60.0, 3),
        "velocity_kms": round(v / 1000.0, 4),
        "clock_offset_us_per_day": clock,
        "globe_radius_ratio": round(a_km / R_EQUATOR_KM, 4),
        "source": defn["source"],
        "confidence": defn["confidence"],
        "lifecycle": defn["lifecycle"],
    }


# ---------- B. 滑块扫描曲线 400–42000 km（≥80 点）+ 交叉高度 ----------

SLIDER_ALT_MIN, SLIDER_ALT_MAX, SLIDER_POINTS = 400.0, 42000.0, 96


def slider_point(alt_km: float) -> dict:
    r_m, v, _ = orbit_from_altitude(alt_km)
    sr, gr, ecc, net = clock_effects(r_m, v, 0.0)
    return {
        "altitude_km": round(alt_km, 3),
        "v_kms": round(v / 1000.0, 4),
        "sr_us_per_day": round(sr, 4),
        "gr_us_per_day": round(gr, 4),
        "net_us_per_day": round(net, 4),
        "ecc_term_us_per_day": round(ecc, 4),
    }


def net_at(alt_km: float) -> float:
    r_m, v, _ = orbit_from_altitude(alt_km)
    return clock_effects(r_m, v, 0.0)[3]


def cross_altitude() -> dict:
    """净差为零的交叉高度：解析 r=3R⊕/2 → h=R⊕/2；二分法复现到 1 km。"""
    analytic = R_EQUATOR_KM / 2.0
    lo, hi = SLIDER_ALT_MIN, SLIDER_ALT_MAX
    for _ in range(60):
        mid = (lo + hi) / 2.0
        if net_at(mid) < 0.0:
            lo = mid
        else:
            hi = mid
    bisect = (lo + hi) / 2.0
    return {
        "cross_altitude_km": round(bisect),
        "detail": {
            "altitude_km": round(bisect, 3),
            "analytic_altitude_km": round(analytic, 3),
            "method": "二分法在 [400,42000]km 求 net=0；解析解 r=3R⊕/2 即 h=R⊕/2；"
                       "对外口径取整到 1 km 供滑杆两线交叉定位",
            "net_us_per_day": round(net_at(bisect), 6),
        },
    }


def build_slider_curve() -> dict:
    points = [slider_point(SLIDER_ALT_MIN + (SLIDER_ALT_MAX - SLIDER_ALT_MIN) * i / (SLIDER_POINTS - 1))
              for i in range(SLIDER_POINTS)]
    cross = cross_altitude()
    return {
        "schemaVersion": 1,
        "topic": "relativity",
        "meta": {
            "altitudeRangeKm": [SLIDER_ALT_MIN, SLIDER_ALT_MAX],
            "sampleCount": SLIDER_POINTS,
            "spacing": "等距线性采样；圆轨道 e=0，偏心项恒为 0；速度/钟差与 satellites.json 同源公式推算",
        },
        "cross_altitude_km": cross["cross_altitude_km"],
        "cross_altitude": cross["detail"],
        "points": points,
    }


# ---------- C. 过境几何样例（仰角 ≥10° 判可见；球面几何）----------

def best_pass(alt_km: float, inc_deg: float, station: dict) -> dict | None:
    """离线圆轨道单周期采样，取仰角最高的一段过境；返回窗口几何样例。

    口径：地球按 R=6371 km 球面，观测者海拔 0 m，忽略大气折射与地形遮蔽。
    """
    r_m, period_s = orbit_from_altitude(alt_km, R_SPHERE_KM)[:2]
    step = PASS_THRESHOLDS["sampleStepSec"]
    min_el = PASS_THRESHOLDS["minElevationDeg"]
    n_samples = int(period_s // step) + 1
    run: list[tuple[int, float, float, float]] = []
    best: list[tuple[int, float, float, float]] = []
    best_el = -90.0
    for k in range(n_samples):
        t = min(period_s, k * step)
        az, el, rho = enu_az_el(_sat_ecef(r_m, period_s, inc_deg, t), station,
                                r_earth_m=R_SPHERE_KM * 1000.0)
        if el >= min_el:
            run.append((k, az, el, rho))
        else:
            if run:
                mx = max(x[2] for x in run)
                if mx > best_el:
                    best_el, best = mx, run
                run = []
    if run:
        mx = max(x[2] for x in run)
        if mx > best_el:
            best = run
    if not best:
        return None
    a0, a1 = best[0], best[-1]
    sweep = abs(a1[1] - a0[1])
    sweep = min(sweep, 360.0 - sweep)
    apex = max(best, key=lambda x: x[2])
    return {
        "max_elev_deg": round(apex[2], 2),
        "window_min": round((a1[0] - a0[0]) * step / 60.0, 2),
        "range_km": round(apex[3] / 1000.0, 2),
        "azimuth_sweep_deg": round(sweep, 2),
        "entry_az_deg": round(a0[1], 2),
        "exit_az_deg": round(a1[1], 2),
    }


def build_pass_geometry(sats: list[dict]) -> dict:
    observer = SELF_TEST_STATIONS[1]  # 赤道原点演示样例（三代表星在离线模型下均有过境）
    by_id = {s["id"]: s for s in sats}
    passes: list[dict] = []
    for sid in ("iss", "gps", "beidou_geo"):
        s = by_id[sid]
        sample = best_pass(s["altitude_km"]["mean_km"], s["orbit"]["i_deg"], observer)
        entry = {
            "sat": sid,
            "name": s["name"],
            "nameEn": s["nameEn"],
            "method": "球面几何：圆轨道 e=0、地球半径 6371 km、观测者海拔 0 m；"
                      "ENU 矢量解算 az/el/斜距，仰角 ≥10° 判可见；单周期离线采样，非实时 TLE 预报",
        }
        if sample is None:
            entry.update({"max_elev_deg": None, "window_min": None, "range_km": None,
                          "azimuth_sweep_deg": None,
                          "note": "该演示观测点在本离线圆轨道单周期内无 ≥10° 过境，字段置 null"})
        else:
            entry.update(sample)
        passes.append(entry)
    return {
        "schemaVersion": 1,
        "topic": "relativity",
        "criterion": {
            "min_elevation_deg": PASS_THRESHOLDS["minElevationDeg"],
            "observer_altitude_m": 0,
            "earth_radius_km": R_SPHERE_KM,
            "orbit_model": "circular",
            "geometry": "spherical",
            "assumptions": [
                "圆轨道 e=0，未展开偏心率周期项与轨道摄动",
                "地球按半径 6371 km 球面近似，未做 WGS84 椭球修正",
                "观测者海拔 0 m（海平面）",
                "忽略大气折射、地形遮蔽与日月引力扰动",
            ],
            "visibility_rule": "中央角 σ 为观测者与星下点夹角；"
                               "el=asin((r·cosσ−R)/sqrt(r²+R²−2rR·cosσ))；el≥min_elevation_deg 判可见",
        },
        "representative_observer": {
            "lat_deg": observer["latDeg"],
            "lng_deg": observer["lngDeg"],
            "alt_m": 0,
            "label": "赤道原点（演示样例，非真实观察者；真实站点由 app 运行期定位传入）",
        },
        "passes": passes,
    }


# ---------- D. derivation / lab 可复算链路 ----------

FORMULA_TOL = "相对误差 < 1e-3；近零项并走 0.01 μs/日 绝对残差线"


def build_derivation(gps: dict) -> dict:
    c = gps["clock_offset_us_per_day"]
    stages = [
        {
            "index": 1,
            "title": "地面参考钟（地面观测者手机系统钟）",
            "symbol": "t0",
            "formula": "Δt = 0（基准钟，不参与相对论频差复算）",
            "inputs": [],
            "output": {"name": "参考钟频差", "unit": "μs/日", "value": 0.0},
            "tolerance": "基准恒零，不参与容差比对",
            "valueUsPerDay": 0.0,
            "explain": "站在地面的观测钟作为基准，狭义与广义效应都取零，后续各段相对它计量。",
            "source": "S1 Ashby 2003 §2；口径由本脚本固定",
        },
        {
            "index": 2,
            "title": "轨道速度 → 狭义相对论变慢",
            "symbol": "t_SR",
            "formula": "Δt_SR/Δt ≈ −v²/(2c²)，v=sqrt(GM/r)，乘 86400·1e6 折 μs/日",
            "inputs": [
                {"name": "v", "symbol": "v", "unit": "m/s", "note": "卫星圆轨道速度 sqrt(GM/r)"},
                {"name": "c", "symbol": "c", "unit": "m/s", "note": "真空光速 299792458"},
                {"name": "r", "symbol": "r", "unit": "m", "note": "轨道地心距"},
                {"name": "GM", "symbol": "μ", "unit": "m³/s²", "note": "地球引力常数 3.986004418e14"},
            ],
            "output": {"name": "狭义动钟变慢分量", "unit": "μs/日", "value": c["sr_us_per_day"]},
            "tolerance": FORMULA_TOL,
            "valueUsPerDay": c["sr_us_per_day"],
            "explain": "卫星相对地心参考系运动，动钟变慢；速度越高负效应越大。",
            "source": "S1 Ashby 2003 §3.1",
        },
        {
            "index": 3,
            "title": "引力势升高 → 广义相对论变快",
            "symbol": "t_GR",
            "formula": "Δt_GR/Δt ≈ ΔU/c²，ΔU=GM(1/R⊕−1/r)，乘 86400·1e6 折 μs/日",
            "inputs": [
                {"name": "ΔU", "symbol": "ΔU", "unit": "J/kg", "note": "单位质量引力势差 GM(1/R⊕−1/r)"},
                {"name": "R⊕", "symbol": "R⊕", "unit": "m", "note": "地球赤道半径 6378137"},
                {"name": "r", "symbol": "r", "unit": "m", "note": "轨道地心距"},
            ],
            "output": {"name": "广义引力频移分量", "unit": "μs/日", "value": c["gr_us_per_day"]},
            "tolerance": FORMULA_TOL,
            "valueUsPerDay": c["gr_us_per_day"],
            "explain": "卫星处于更弱引力势，钟变快；高度越高正效应越大。",
            "source": "S1 Ashby 2003 §3.2",
        },
        {
            "index": 4,
            "title": "净钟差与偏心率周期项",
            "symbol": "t_net",
            "formula": "net = Δt_SR + Δt_GR + Δt_e；Δt_e = 2ev/c²（椭圆起伏幅度，圆轨道为 0）",
            "inputs": [
                {"name": "e", "symbol": "e", "unit": "无量纲", "note": "轨道偏心率"},
                {"name": "Δt_e", "symbol": "Δt_e", "unit": "μs/日", "note": "偏心率周期起伏幅度，圆轨道为 0"},
            ],
            "output": {"name": "净日差", "unit": "μs/日", "value": c["net_us_per_day"]},
            "tolerance": FORMULA_TOL,
            "valueUsPerDay": c["net_us_per_day"],
            "explain": "两项相抵得净日差；椭圆轨道另有周期起伏，圆轨道近似为零。",
            "source": "S1 Ashby 2003 §3.3；S2 NIST 1229",
            "gpsFactoryOffsetUsPerDay": c["net_us_per_day"],
            "literatureReferenceUsPerDay": GPS_LITERATURE_US_PER_DAY,
            "literatureDiffUsPerDay": round(c["net_us_per_day"] - GPS_LITERATURE_US_PER_DAY, 4),
        },
    ]
    return {"schemaVersion": 1, "topic": "relativity",
            "note": "四段演化以 GPS 标称轨道为示范星；逐颗数值见 satellites.json。",
            "stages": stages}


def lab_formulas() -> list[dict]:
    return [
        {"symbol": "v", "formula": "v = sqrt(GM/r)，r=(R⊕+h)·1000",
         "inputs": [{"name": "GM", "symbol": "μ", "unit": "m³/s²", "note": "地球引力常数"},
                    {"name": "r", "symbol": "r", "unit": "m", "note": "地心距"},
                    {"name": "h", "symbol": "h", "unit": "km", "note": "轨道高度"}],
         "output": {"name": "轨道速度", "unit": "km/s"}, "tolerance": FORMULA_TOL},
        {"symbol": "T", "formula": "T = 2π·sqrt(r³/GM)",
         "inputs": [{"name": "r", "symbol": "r", "unit": "m", "note": "地心距"},
                    {"name": "GM", "symbol": "μ", "unit": "m³/s²", "note": "地球引力常数"}],
         "output": {"name": "轨道周期", "unit": "min"}, "tolerance": FORMULA_TOL},
        {"symbol": "sr", "formula": "sr = −v²/(2c²)·86400·1e6",
         "inputs": [{"name": "v", "symbol": "v", "unit": "m/s", "note": "轨道速度"},
                    {"name": "c", "symbol": "c", "unit": "m/s", "note": "真空光速"}],
         "output": {"name": "狭义分量", "unit": "μs/日"}, "tolerance": FORMULA_TOL},
        {"symbol": "gr", "formula": "gr = GM(1/R⊕−1/r)/c²·86400·1e6",
         "inputs": [{"name": "R⊕", "symbol": "R⊕", "unit": "m", "note": "地球赤道半径"},
                    {"name": "r", "symbol": "r", "unit": "m", "note": "地心距"}],
         "output": {"name": "广义分量", "unit": "μs/日"}, "tolerance": FORMULA_TOL},
        {"symbol": "net", "formula": "net = sr + gr + ecc_term（圆轨道 ecc_term=0）",
         "inputs": [{"name": "sr", "symbol": "sr", "unit": "μs/日", "note": "狭义分量"},
                    {"name": "gr", "symbol": "gr", "unit": "μs/日", "note": "广义分量"},
                    {"name": "ecc_term", "symbol": "Δt_e", "unit": "μs/日", "note": "偏心项"}],
         "output": {"name": "净日差", "unit": "μs/日"}, "tolerance": FORMULA_TOL},
        {"symbol": "cross", "formula": "net=0 → r=3R⊕/2 → h=R⊕/2",
         "inputs": [{"name": "R⊕", "symbol": "R⊕", "unit": "km", "note": "地球赤道半径"}],
         "output": {"name": "交叉高度", "unit": "km"}, "tolerance": "与解析解误差 < 1 km"},
    ]


def build_lab(sats: list[dict]) -> dict:
    LAB_ALT_MIN, LAB_ALT_MAX, LAB_POINTS = 200.0, 42000.0, 96
    points = []
    for i in range(LAB_POINTS):
        alt = LAB_ALT_MIN + (LAB_ALT_MAX - LAB_ALT_MIN) * i / (LAB_POINTS - 1)
        r_m, v, _ = orbit_from_altitude(alt)
        sr, gr, _, net = clock_effects(r_m, v, 0.0)
        points.append({"altitudeKm": round(alt, 3), "speedKms": round(v / 1000.0, 4),
                       "vOverC": round(v / C, 8), "srUsPerDay": round(sr, 4),
                       "grUsPerDay": round(gr, 4), "netUsPerDay": round(net, 4)})
    anchors = {}
    for sid in ("iss", "gps", "beidou_geo"):
        s = next(x for x in sats if x["id"] == sid)
        anchors[sid] = {"altitudeKm": s["altitude_km"]["mean_km"],
                        "netUsPerDay": s["clock_offset_us_per_day"]["net_us_per_day"],
                        "srUsPerDay": s["clock_offset_us_per_day"]["sr_us_per_day"],
                        "grUsPerDay": s["clock_offset_us_per_day"]["gr_us_per_day"]}
    analytic = R_EQUATOR_KM / 2.0
    lo, hi = LAB_ALT_MIN, LAB_ALT_MAX
    for _ in range(60):
        mid = (lo + hi) / 2.0
        if net_at(mid) < 0.0:
            lo = mid
        else:
            hi = mid
    bisect = (lo + hi) / 2.0
    critical = {"altitudeKm": round(bisect, 3), "analyticAltitudeKm": round(analytic, 3),
                "method": "二分法在 [200,42000]km 求 net=0；解析解 r=3R⊕/2 即 h=R⊕/2",
                "netUsPerDay": round(net_at(bisect), 6)}
    return {"schemaVersion": 1, "topic": "relativity",
            "meta": {"altitudeRangeKm": [LAB_ALT_MIN, LAB_ALT_MAX], "sampleCount": LAB_POINTS,
                     "spacing": "等距线性采样；速度/钟差均由同一公式推算，与 satellites.json 同源"},
            "criticalPoint": critical, "anchors": anchors, "points": points,
            "formulas": lab_formulas()}


# ---------- 其余既有数据包（结构保持，按新 schema 取数）----------

def build_anchor(sats: list[dict]) -> dict:
    per = []
    for s in sats:
        ratio = s["orbit"]["a_km"] / R_EQUATOR_KM
        alt = s["altitude_km"]["mean_km"]
        factor = 0.45 if alt < 500 else (0.70 if alt > 30000 else 0.58)
        per.append({"id": s["id"], "orbitRadiusInEarthRadii": round(ratio, 4),
                    "minTapRadiusPx": 44,
                    "highlight": {"style": "warmGoldRing", "color": "#E8B85A", "note": "暖金环"},
                    "cameraPushIn": {"distanceFactor": factor}})
    return {"schemaVersion": 1,
            "note": "仅供渲染层消费，不含渲染参数实现；2D 与 3D 共用同一份 satellites.json 与 "
                    "derivation.json，只是投影不同。",
            "satellites": per,
            "groundMode": {"projection": "mercator", "minZoomShow": 3, "tapRadiusPx": 40,
                           "trackStyle": "暖金实线", "footprintStyle": "暖金环 0.35 透明度",
                           "camera": "仅平移不旋转",
                           "note": "2D 地图：星下点轨迹推进 + 可见性圈；第一人称天球见 observer_runtime.json。"}}


def build_ground_track(sats: list[dict]) -> dict:
    items = []
    for s in sats:
        alt = s["altitude_km"]["mean_km"]
        r_m, period_s = orbit_from_altitude(alt)[:2]
        fp_km, rho = footprint(r_m)
        items.append({"id": s["id"], "subsats": subsat_track(r_m, period_s, s["orbit"]["i_deg"]),
                      "footprintRadiusKm": round(fp_km, 3),
                      "footprintCentralAngleRad": round(rho, 6),
                      "windows": visibility_windows(r_m, period_s, s["orbit"]["i_deg"])})
    return {"schemaVersion": 1,
            "note": "星下点按 Kepler 圆轨道 + WGS84 球面近似离线推算，不调外部 API；三种视角共用本包数据。",
            "defaultObserver": None, "selfTestStations": SELF_TEST_STATIONS,
            "passThresholds": PASS_THRESHOLDS,
            "visibilityCriterion": "站点纬度绝对值 > 轨道倾角：无天顶通道；可见判据 el≥minElevationDeg，"
                                   "过境持续≥minDurationSec。",
            "stalenessPolicy": {"okDays": 7, "warnDays": 30,
                                "note": "离线根数随 epoch 推移误差增长；7 天内可用，30 天后 confidence 降 low。"},
            "satellites": items}


def build_observer(sats: list[dict]) -> dict:
    ahead = {s["id"]: s["clock_offset_us_per_day"]["net_us_per_day"] for s in sats}
    return {"schemaVersion": 1, "topic": "relativity",
            "note": "说明性数据：app 侧按此实现计算链，数据侧只提供常数与阈值；不接实时 TLE 更新。",
            "computationChain": ["观察者经纬 + UTC", "GMST 恒星时", "ECI 卫星位置",
                                 "站点 ECEF 位置", "相对矢量 ρ", "方位角 az / 仰角 el / 斜距"],
            "constants": {"GM": GM, "R_EQUATOR_KM": R_EQUATOR_KM, "C": C,
                          "OMEGA_E": OMEGA_E, "WGS84_f": WGS84_F},
            "sources": ["WGS84 公开参数", "IAU GMST 公式；NIST 时间服务公开说明"],
            "skyProjection": {"projection": "spherical_altaz", "fovDeg": {"default": 60},
                              "upAxis": "phoneY", "sensorRequired": ["compass", "gyro"],
                              "fallback": "无罗盘/陀螺仪时退回触屏拖动天球，不得空白态"},
            "phoneClock": {"referenceClock": "用户手机系统钟（地面参考钟）",
                           "satelliteAheadUsPerDay": ahead,
                           "phoneDriftNote": "手机晶振典型 ±20 ppm ≈ ±1.728 秒/日，属本地硬件漂移，"
                                             "必须与相对论效应分开标注，不得计入相对论数值。",
                           "measurable": "相对论量级为 μs/日，肉眼与普通秒表不可辨；需靠 GPS 授时比对"
                                         "（接收机 1PPS 与本地钟比对）才能测出。"},
            # D 节：器件日漂与相对论效应是两个独立项，禁止合并记账
            "clock_separation": {
                "items": [
                    {"item": "手机晶振日漂", "unit": "ppm；秒/日",
                     "nature": "本地硬件器件误差，随温度、老化与供电漂移，与轨道速度和引力势无关",
                     "typical_ppm": 20.0, "typical_drift_seconds_per_day": 1.728},
                    {"item": "相对论效应", "unit": "μs/日",
                     "nature": "卫星钟相对地面参考钟的狭义变慢 + 广义变快 + 偏心项合成，"
                               "由轨道速度与引力势决定",
                     "components": ["sr_us_per_day", "gr_us_per_day", "ecc_term_us_per_day"]},
                ],
                "rule": "两项独立记账、分列展示：晶振漂移不进相对论数值，相对论数值也不抵补晶振漂移；"
                        "核对时晶振项对器件标称精度比对，相对论项对公式复算值比对，禁止合并成一个残差。",
            },
            "defaultObserver": {'latLng': None,
             'altM': None,
             'source': '运行期由系统定位提供；数据包不烘焙任何真实用户位置',
             'fallbackLatLng': {'latDeg': 0.0, 'lngDeg': 0.0},
             'fallbackAltM': 0.0,
             'fallbackLabel': '赤道原点（专题演示默认点）',
             'note': '仓内无默认观测者位置数据（ground_track.defaultObserver 同为 null；selfTestStations '
                     '北京/赤道/悉尼三站仅算法对照，不做默认观察者），故位置与海拔写 null，不以估算凑数。由系统定位提供，缺失时取该专题演示默认点 0.0, 0.0（与 '
                     'ground_track.selfTestStations 的 equator 同坐标，海拔兜底 0 m '
                     '海平面）；该兜底点仅用于无定位时不空白态，不代表任何真实观测者位置。'},
            "initialAttitude": {'azDeg': 0.0,
             'elDeg': 0.0,
             'note': '进入第一人称天球时镜头初始对准地平正北（az=0°，正北顺时针 0–360）、地平高度 '
                     '0°（el=0°）。有罗盘/陀螺仪时由传感器航向与俯仰覆盖这两个初值；缺传感器降级为手动拖动时，这两个初值即拖动起点。'},
            "dragToAzEl": {'mapping': '水平拖动位移占屏宽比例 → az 增量；垂直拖动位移占屏高比例 → el 增量',
             'azPerScreenWidthDeg': 60.0,
             'elPerScreenHeightDeg': 60.0,
             'referenceViewportPx': {'width': 1080, 'height': 1920},
             'azPerPixel': 0.0556,
             'elPerPixel': 0.0313,
             'azWrapDeg': 360.0,
             'elClampDeg': [-90.0, 90.0],
             'direction': '右拖 az 增大（正北 0° 顺时针）；上拖 el 增大，下拖 el 减小',
             'note': '口径：skyProjection.fovDeg.default=60°，整屏横向拖动一个屏宽对应 az 走一个 FOV（60°），整屏纵向拖动一个屏高对应 el '
                     '走 60°；度/像素按参考屏 1080×1920 折算（60/1080≈0.0556，60/1920=0.0313），R4 接线须按运行期真实 View '
                     '尺寸重算每像素度数，不得把参考值写死。el 夹在 −90~90，az 按 360° 循环；拖拽增量只改镜头指向，不回写星历与过境窗口。'},
            "terrainOcclusion": {'available': False,
             'fallback': '球面地平线',
             'reason': 'D-13 高程栅格 map/heightmaps/world 未接线',
             'dataPath': 'app/src/main/assets/map/heightmaps/world/',
             'note': '栅格 z2–z5 瓦片与 _defects.tsv / _missing.tsv / _sample.json 已落盘，但 main 代码无消费 '
                     'heightmaps/world 的接线；当前可见性按 WGS84 球面几何地平线判定，不读高程场、不做山体遮蔽，UI '
                     '不得标注地形遮蔽结论，高程场接线到位后再翻 available。'},
            "stalenessPolicy": {"okDays": 7, "warnDays": 30}}


DATA_FILES = ["satellites.json", "derivation.json", "globe_anchor.json", "ground_track.json",
              "observer_runtime.json", "lab.json", "slider_curve.json", "pass_geometry.json",
              "sources.md"]


# ---------- 校验门禁 ----------

def azel_self_test(errs: list[str]) -> None:
    """同一时刻北京/悉尼两站，ENU 法与独立球面三角法 az/el 互证，误差 <0.1°。"""
    r_m, _, T = orbit_from_altitude(400.0)
    t = T / 3.0
    ecef = _sat_ecef(r_m, T, 51.6, t)
    lat = math.degrees(math.asin(ecef[2] / r_m))
    lng = math.degrees(math.atan2(ecef[1], ecef[0]))
    for st in SELF_TEST_STATIONS:
        az1, el1, _ = enu_az_el(ecef, st)
        az2, el2 = spherical_az_el(lat, lng, st, r_m)
        if abs(el1 - el2) > 0.1:
            errs.append(f"az/el 仰角互证超差 {st['id']}: {el1:.3f} vs {el2:.3f}")
        daz = abs(az1 - az2) % 360.0
        if min(daz, 360.0 - daz) > 0.1:
            errs.append(f"az/el 方位角互证超差 {st['id']}: {az1:.3f} vs {az2:.3f}")


def check_lab(lab: dict, sats: list[dict], errs: list[str]) -> None:
    pts = lab["points"]
    nets = [p["netUsPerDay"] for p in pts]
    for a, b in zip(nets, nets[1:]):  # 解析模型下 net 随高度单调上升
        if b < a - 1e-9:
            errs.append("lab 净差非单调")
    for sid, anchor in lab["anchors"].items():
        s = next(x for x in sats if x["id"] == sid)
        clk = s["clock_offset_us_per_day"]
        if abs(anchor["netUsPerDay"] - clk["net_us_per_day"]) > 1e-3:
            errs.append(f"lab 锚点 {sid} net 与 satellites.json 不一致")
        if abs(anchor["srUsPerDay"] - clk["sr_us_per_day"]) > 1e-3:
            errs.append(f"lab 锚点 {sid} sr 与 satellites.json 不一致")
        if abs(anchor["grUsPerDay"] - clk["gr_us_per_day"]) > 1e-3:
            errs.append(f"lab 锚点 {sid} gr 与 satellites.json 不一致")
    cp = lab["criticalPoint"]
    if not (200.0 <= cp["altitudeKm"] <= 42000.0):
        errs.append("临界高度落在采样区间外")
    if abs(cp["altitudeKm"] - cp["analyticAltitudeKm"]) > 1.0:
        errs.append("二分法临界高度未复现解析解（>1km）")


def validate(sats, deriv, anchor, track, observer, lab, slider, passes) -> tuple[float, list[str]]:
    errs: list[str] = []
    worst = 0.0
    for s in sats:  # 钟差自洽：SR+GR+ECC ≈ net，误差 <0.1%
        c = s["clock_offset_us_per_day"]
        comp = c["sr_us_per_day"] + c["gr_us_per_day"] + c["ecc_term_us_per_day"]
        rel = abs(comp - c["net_us_per_day"]) / max(abs(c["net_us_per_day"]), 1e-9)
        worst = max(worst, rel)
        if rel > 0.001:
            errs.append(f"{s['id']} 钟差自洽误差 {rel:.3%}")
        if not s["source"] or not s["confidence"]:
            errs.append(f"{s['id']} 缺 source/confidence")
        ratio = s["orbit"]["a_km"] / R_EQUATOR_KM
        ratio2 = (R_EQUATOR_KM + s["altitude_km"]["mean_km"]) / R_EQUATOR_KM
        if abs(ratio - ratio2) / ratio2 > 0.005:
            errs.append(f"{s['id']} 地球半径比与高度不一致")
    if len(deriv["stages"]) != 4:
        errs.append("derivation 非 4 段")
    by_id = {x["id"]: x for x in track["satellites"]}
    for s in sats:  # 轨迹连续性 + 可见性圈与高度自洽 <1%
        item = by_id[s["id"]]
        pts = item["subsats"]
        for a, b in zip(pts, pts[1:]):
            if abs(b["unwrapLng"] - a["unwrapLng"]) > 180.0:
                errs.append(f"{s['id']} 星下点经度断线")
        r_m = (R_EQUATOR_KM + s["altitude_km"]["mean_km"]) * 1000.0
        expect = R_EQUATOR_KM * math.acos(max(-1.0, min(1.0, R_EQUATOR_KM * 1000.0 / r_m)))
        if abs(item["footprintRadiusKm"] - expect) / expect > 0.01:
            errs.append(f"{s['id']} 可见性圈半径与高度不自洽")
        for st_id, wins in item["windows"].items():
            for w in wins:
                if w["maxElDeg"] < PASS_THRESHOLDS["minElevationDeg"]:
                    errs.append(f"{s['id']}/{st_id} 窗口仰角低于阈值")
    azel_self_test(errs)
    k = observer["constants"]  # 天球常数与主包同一套
    if not (k["GM"] == GM and k["R_EQUATOR_KM"] == R_EQUATOR_KM and k["C"] == C):
        errs.append("observer_runtime 常数与 satellites 不一致")
    if "clock_separation" not in observer:
        errs.append("observer_runtime 缺 clock_separation 节")
    check_lab(lab, sats, errs)
    if len(slider["points"]) < 80:
        errs.append("滑块曲线采样点不足 80")
    if slider["cross_altitude_km"] is None:
        errs.append("滑块曲线缺交叉高度")
    if len(passes["passes"]) != 3:
        errs.append("过境样例非三颗代表星")
    for p in passes["passes"]:
        if p["max_elev_deg"] is not None and p["max_elev_deg"] < PASS_THRESHOLDS["minElevationDeg"]:
            errs.append(f"{p['sat']} 样例仰角低于阈值")
    return worst, errs


def _rows(name: str, docs: dict) -> int:
    if name == "satellites.json":
        return len(docs[name]["satellites"])
    if name == "derivation.json":
        return len(docs[name]["stages"])
    if name == "lab.json":
        return len(docs[name]["points"])
    if name == "ground_track.json" or name == "globe_anchor.json":
        return len(docs[name]["satellites"])
    if name == "slider_curve.json":
        return len(docs[name]["points"])
    if name == "pass_geometry.json":
        return len(docs[name]["passes"])
    if name == "observer_runtime.json":
        return len(docs[name])
    return 0


def write_files(docs: dict) -> None:
    os.makedirs(REL_DIR, exist_ok=True)
    for name in DATA_FILES:
        if name == "sources.md":
            continue  # 静态来源说明，随包登记哈希，不由脚本生成
        path = os.path.join(REL_DIR, name)
        with open(path, "w", encoding="utf-8") as f:
            json.dump(docs[name], f, ensure_ascii=False, indent=1)
            f.write("\n")


def build_docs() -> dict:
    sats = [build_satellite(d) for d in SATELLITE_DEFS]
    gps = next(x for x in sats if x["id"] == "gps")
    return {
        "satellites.json": {"schemaVersion": 1, "topic": "relativity", "satellites": sats},
        "derivation.json": build_derivation(gps),
        "globe_anchor.json": build_anchor(sats),
        "ground_track.json": build_ground_track(sats),
        "observer_runtime.json": build_observer(sats),
        "lab.json": build_lab(sats),
        "slider_curve.json": build_slider_curve(),
        "pass_geometry.json": build_pass_geometry(sats),
    }


def refresh_manifest(docs: dict) -> dict:
    files = []
    for name in DATA_FILES:
        path = os.path.join(REL_DIR, name)
        with open(path, "rb") as f:
            data = f.read()
        files.append({"path": f"app/src/main/assets/topics/relativity/{name}",
                      "rows": _rows(name, docs), "bytes": len(data),
                      "sha256": hashlib.sha256(data).hexdigest()})
    return {"schemaVersion": 1, "topic": "relativity",
            "license": "公开学术文献引用 + WGS84 公版参数；逐条出处见 sources.md",
            "lastUpdated": DERIVATION_DATE, "files": files,
            "counts": {"satellites": 6, "stages": 4, "groundTracks": 6,
                        "labPoints": 96, "sliderPoints": SLIDER_POINTS,
                        "passSamples": 3, "selfTestStations": 3}}


def load_disk() -> dict:
    docs = {}
    for name in DATA_FILES:
        if name == "sources.md":
            continue
        with open(os.path.join(REL_DIR, name), encoding="utf-8") as f:
            docs[name] = json.load(f)
    return docs


def repair_satellites() -> tuple[dict, list[str]]:
    """无损补齐 satellites.json 的嵌套 clock/orbit 信封（仅脚本侧修复）。

    背景：盘件历史/外部同步快照被写成扁平六根数 schema，缺校验脚本与核心 DTO
    预期的嵌套 ``clock`` 块与嵌套 ``orbit`` 镜像键。本函数：
      - 按 SATELLITE_DEFS 用同一构造公式算出规范嵌套 orbit/clock；
      - 先把盘上扁平物理值（高度/速度/周期/SR/GR/net）与公式值逐项核对，
        超差则记入告警、不强行覆盖；
      - 仅在记录上**合并**嵌套键，保留全部既有扁平字段与其它键，不删条目、
        不臆造数值；其余相对论文档一律不重建。
    返回 (修复后文档, 告警列表)。
    """
    path = os.path.join(REL_DIR, "satellites.json")
    with open(path, encoding="utf-8") as f:
        doc = json.load(f)
    defn_by_id = {d["id"]: d for d in SATELLITE_DEFS}
    warnings: list[str] = []
    for rec in doc["satellites"]:
        defn = defn_by_id.get(rec["id"])
        if defn is None:
            warnings.append(f"{rec['id']} 不在 SATELLITE_DEFS，跳过嵌套补齐")
            continue
        canon = build_satellite(defn)
        # 盘上扁平值与公式值交叉核对（容差：高度 1km、速度 1e-4 km/s、钟差 0.01 μs/日）
        flat_alt = rec.get("altitude_km", {}).get("mean_km")
        flat_vel = rec.get("velocity_kms")
        flat_off = rec.get("clock_offset_us_per_day", {})
        if flat_alt is not None and abs(flat_alt - defn["altitudeKm"]) > 1.0:
            warnings.append(f"{rec['id']} 扁平高度 {flat_alt} 与公式 {defn['altitudeKm']} 超差")
        if flat_vel is not None and abs(flat_vel - canon["orbit"]["speedKms"]) > 1e-4:
            warnings.append(f"{rec['id']} 扁平速度 {flat_vel} 与公式 {canon['orbit']['speedKms']} 超差")
        for key, canon_key in (("sr_us_per_day", "refSrUsPerDay"),
                               ("gr_us_per_day", "refGrUsPerDay"),
                               ("net_us_per_day", "refNetUsPerDay")):
            if key in flat_off and abs(flat_off[key] - canon["clock"][canon_key]) > 0.01:
                warnings.append(f"{rec['id']} 扁平 {key} 与公式 {canon_key} 超差")
        # 合并：既有扁平 orbit 键保留，叠加规范嵌套镜像键；clock 取规范嵌套块
        rec["orbit"] = {**rec.get("orbit", {}), **canon["orbit"]}
        rec["clock"] = canon["clock"]
    return doc, warnings


def refresh_manifest_hashes() -> dict:
    """仅按磁盘现状重算清单 bytes/sha256，保留登记的 rows，不重生成任何数据内容。"""
    mpath = os.path.join(REL_DIR, "topic_relativity_manifest.json")
    with open(mpath, encoding="utf-8") as f:
        manifest = json.load(f)
    for entry in manifest["files"]:
        path = os.path.join(REPO_ROOT, entry["path"])
        if not os.path.exists(path):
            continue
        with open(path, "rb") as f:
            data = f.read()
        entry["bytes"] = len(data)
        entry["sha256"] = hashlib.sha256(data).hexdigest()
    return manifest


def _validate_from_docs(docs: dict) -> tuple[float, list[str]]:
    return validate(docs["satellites.json"]["satellites"], docs["derivation.json"],
                    docs["globe_anchor.json"], docs["ground_track.json"],
                    docs["observer_runtime.json"], docs["lab.json"],
                    docs["slider_curve.json"], docs["pass_geometry.json"])


def cmd_update() -> int:
    docs = build_docs()
    write_files(docs)
    manifest = refresh_manifest(docs)
    with open(os.path.join(REL_DIR, "topic_relativity_manifest.json"), "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=1)
        f.write("\n")
    worst, errs = _validate_from_docs(docs)
    gps_net = next(x["clock_offset_us_per_day"]["net_us_per_day"]
                   for x in docs["satellites.json"]["satellites"] if x["id"] == "gps")
    if errs:
        for e in errs:
            print("CHECK-FAIL:", e)
        return 1
    print(f"RELATIVITY: OK（卫星 6 / 段 4 / GPS 净差 {gps_net} μs/日 / 自洽误差 {worst * 100:.4f}%）")
    return 0


def cmd_check() -> int:
    docs = load_disk()
    worst, errs = _validate_from_docs(docs)
    with open(os.path.join(REL_DIR, "topic_relativity_manifest.json"), encoding="utf-8") as f:
        manifest = json.load(f)
    for entry in manifest["files"]:
        path = os.path.join(REPO_ROOT, entry["path"])
        with open(path, "rb") as f:
            digest = hashlib.sha256(f.read()).hexdigest()
        if digest != entry["sha256"]:
            errs.append(f"清单哈希不一致：{entry['path']}")
    gps_net = next(x["clock_offset_us_per_day"]["net_us_per_day"]
                   for x in docs["satellites.json"]["satellites"] if x["id"] == "gps")
    if errs:
        for e in errs:
            print("CHECK-FAIL:", e)
        return 1
    print(f"RELATIVITY: OK（卫星 6 / 段 4 / GPS 净差 {gps_net} μs/日 / 自洽误差 {worst * 100:.4f}%）")
    return 0


def cmd_repair_satellites() -> int:
    """窄口径修复：只补 satellites.json 嵌套信封 + 刷新清单哈希，随后跑 --check。"""
    doc, warnings = repair_satellites()
    path = os.path.join(REL_DIR, "satellites.json")
    with open(path, "w", encoding="utf-8") as f:
        json.dump(doc, f, ensure_ascii=False, indent=1)
        f.write("\n")
    manifest = refresh_manifest_hashes()
    mpath = os.path.join(REL_DIR, "topic_relativity_manifest.json")
    with open(mpath, "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=1)
        f.write("\n")
    for w in warnings:
        print("REPAIR-WARN:", w)
    print("REPAIR: satellites.json 嵌套 clock/orbit 已补齐，清单哈希已按现状刷新")
    return cmd_check()


def main() -> int:
    ap = argparse.ArgumentParser(description="相对论卫星数据层 R2 构建/校验")
    ap.add_argument("--check", action="store_true", help="只校验，不写文件")
    ap.add_argument("--repair-satellites", action="store_true",
                    help="窄口径补齐 satellites.json 嵌套信封并刷新清单哈希（不重建其余文档）")
    ap.add_argument("--date", help="派生日期 YYYY-MM-DD（默认今天；环境变量 LEGADO_DATA_DATE 亦可注入）")
    args = ap.parse_args()
    if args.check:
        return cmd_check()
    if args.repair_satellites:
        return cmd_repair_satellites()
    global DERIVATION_DATE, EPOCH_ISO
    DERIVATION_DATE = _resolve_derivation_date(args.date)
    EPOCH_ISO = f"{DERIVATION_DATE}T00:00:00Z"
    return cmd_update()


if __name__ == "__main__":
    sys.exit(main())
