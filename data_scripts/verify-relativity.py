#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 相对论卫星专题数据侧核单复算脚本（纯标准库，独立实现公式，只读不改数据）。

为什么:
  立项书第四节六条验收硬线第 1/2/3/4 条要求数值可由同仓脚本按公式重算。
  本脚本不依赖 build-relativity.py，独立实现 SR / GR / ECC / 临界高度二分，
  从 satellites.json 取轨道半径 a 与速度 v，与磁盘数据包逐项比对，
  输出两侧数值与相对误差；不联网、不碰 Kotlin、不本地编译、不做 git 写。

适用:
  python3 data_scripts/verify-relativity.py            全量复算并打印逐项比对
  退出码 0 = 全部落在硬线容差内；1 = 存在超差项（仅数据侧判定，不代验收 UI/渲染）。

覆盖:
  第 1/2/3/4 条钟差与临界高度复算；第 5 条数据侧星下点逐点对拍（120 点/星经纬度）
  与可见性圈半径复算。第 5 条端到端三视角闭回、第 6 条触屏降级仍属 R4 接线项。

红线:
  纯标准库；物理常数取自 observer_runtime.json（同包同源），公式本文件独立写一遍；
  相对误差分母取 max(|被比对值|, 1e-9)，近零项并走 0.01 μs/日 绝对线；
  不修改 topics/relativity/** 下任何文件。
"""

from __future__ import annotations

import json
import math
import os
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
REL_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "topics", "relativity")

SECONDS_PER_DAY = 86400.0
# 硬线容差（立项书第四节）
REL_TOL = 0.001          # 第 1/2 条：相对误差 < 0.1%
ABS_FLOOR_US = 0.01      # 净差近零时的绝对残差兜底（μs/日）
GPS_LIT_DIFF_TOL_US = 0.1  # 第 2 条：GPS 净效应对文献 38.5 偏差 < 0.1 μs/日
CRITICAL_TOL_KM = 1.0    # 第 4 条：临界高度二分与解析解误差 < 1 km
GPS_LITERATURE_US = 38.5
TRACK_TOL_DEG = 0.01     # 第 5 条：星下点逐点经纬度偏差 < 0.01°
FOOTPRINT_REL_TOL = 0.005  # 第 5 条：可见性圈半径相对误差 < 0.005


def load(name: str) -> dict:
    with open(os.path.join(REL_DIR, name), encoding="utf-8") as f:
        return json.load(f)


def rel_err(data: float, calc: float) -> float:
    """相对误差 |data-calc| / max(|data|, 1e-9)；近零项由调用方并走绝对线。"""
    denom = max(abs(data), 1e-9)
    return abs(data - calc) / denom


def wrap180(deg: float) -> float:
    """经度折到 [-180, 180) 短弧；跨换日线的对拍按短弧差，不按断经线长差。"""
    while deg >= 180.0:
        deg -= 360.0
    while deg < -180.0:
        deg += 360.0
    return deg


def subsat_independent(r_m: float, n_mean: float, inc_rad: float, t_sec: float,
                       omega_e: float) -> tuple[float, float]:
    """由轨道根数独立重算 t 时刻星下点 (lat°, lng°)，WGS84 球面近似。

    圆轨道 e=0：平近点角 M = n·t，真近点角 u = M；轨道面内 (cos u, sin u)，
    再按倾角绕 x 轴倾斜得 y/z；ECI→ECEF 扣地球自转 ω_E·t。
    与 build-relativity.py 的 subsat_track 几何同源，但公式在本文件独立写一遍。
    """
    u = n_mean * t_sec
    x = r_m * math.cos(u)
    y0 = r_m * math.sin(u)
    y = y0 * math.cos(inc_rad)
    z = y0 * math.sin(inc_rad)
    lat = math.degrees(math.asin(max(-1.0, min(1.0, z / r_m))))
    lng = math.degrees(math.atan2(y, x)) - math.degrees(omega_e * t_sec)
    return lat, lng


def footprint_independent(r_m: float, r_earth_m: float) -> tuple[float, float]:
    """可见性圈：中央角 ρ=acos(R⊕/r)，地面弧长半径 km = R⊕·ρ。"""
    rho = math.acos(max(-1.0, min(1.0, r_earth_m / r_m)))
    return (r_earth_m / 1000.0) * rho, rho


def clock_effects(r_m: float, v_mps: float, e: float, gm: float, r_earth_m: float,
                  c: float) -> tuple[float, float, float, float]:
    """独立实现：返回 (SR, GR, ECC, net)，单位 μs/日。

    SR：动钟变慢 −v²/(2c²)；GR：引力势差 GM(1/R⊕−1/r)/c²；
    ECC：椭圆周期起伏幅度 2ev/c²；net = SR+GR+ECC。
    """
    sr = -(v_mps * v_mps) / (2.0 * c * c) * SECONDS_PER_DAY * 1e6
    gr = gm * (1.0 / r_earth_m - 1.0 / r_m) / (c * c) * SECONDS_PER_DAY * 1e6
    ecc = 2.0 * e * v_mps / (c * c) * SECONDS_PER_DAY * 1e6
    return sr, gr, ecc, sr + gr + ecc


def net_at(alt_km: float, gm: float, r_earth_m: float, c: float) -> float:
    """给定高度 km 的净钟差（圆轨道 e=0），供临界高度二分。"""
    r_m = (r_earth_m / 1000.0 + alt_km) * 1000.0
    v = math.sqrt(gm / r_m)
    sr, gr, _, net = clock_effects(r_m, v, 0.0, gm, r_earth_m, c)
    return net


def main() -> int:
    sats_doc = load("satellites.json")
    deriv = load("derivation.json")
    anchor = load("globe_anchor.json")
    track = load("ground_track.json")
    observer = load("observer_runtime.json")
    lab = load("lab.json")

    const = observer["constants"]
    gm = const["GM"]
    r_earth_m = const["R_EQUATOR_KM"] * 1000.0
    c = const["C"]

    failures: list[str] = []
    rows: list[str] = []

    # ── 第 1/2 条：逐颗 SR/GR/ECC/net 独立复算 + 自洽 ──
    sats = {s["id"]: s for s in sats_doc["satellites"]}
    for sid, s in sats.items():
        orbit = s["orbit"]
        clock = s["clock"]
        r_m = orbit["a"] * 1000.0
        v_mps = orbit["speedKms"] * 1000.0
        e = orbit["e"]
        sr, gr, ecc, net = clock_effects(r_m, v_mps, e, gm, r_earth_m, c)

        checks = [
            ("SR", clock["refSrUsPerDay"], sr),
            ("GR", clock["refGrUsPerDay"], gr),
            ("ECC", clock["refEccTermUsPerDay"], ecc),
            ("net", clock["refNetUsPerDay"], net),
        ]
        for label, data_v, calc_v in checks:
            re = rel_err(data_v, calc_v)
            ok = re <= REL_TOL or abs(data_v - calc_v) <= ABS_FLOOR_US
            rows.append(f"[第1条] {sid:14s} {label:4s} 数据包={data_v:10.4f} 复算={calc_v:10.4f} 相对误差 {re:.6f} {'过' if ok else '超差'}")
            if not ok:
                failures.append(f"{sid} {label} 复算超差")

        # 第 2 条：SR+GR+ECC ≈ net（数据包内部自洽）
        composed = clock["refSrUsPerDay"] + clock["refGrUsPerDay"] + clock["refEccTermUsPerDay"]
        resid = composed - clock["refNetUsPerDay"]
        re_self = rel_err(clock["refNetUsPerDay"], composed)
        ok_self = re_self <= REL_TOL or abs(resid) <= ABS_FLOOR_US
        rows.append(f"[第2条] {sid:14s} 自洽 SR+GR+ECC={composed:.4f} net={clock['refNetUsPerDay']:.4f} 残差={resid:.4f} 相对误差 {re_self:.6f} {'过' if ok_self else '超差'}")
        if not ok_self:
            failures.append(f"{sid} 钟差自洽超差")

    # GPS 对文献 38.5 μs/日
    gps_net = sats["gps"]["clock"]["refNetUsPerDay"]
    lit_diff = gps_net - GPS_LITERATURE_US
    rows.append(f"[第2条] gps 净差={gps_net:.4f} 文献={GPS_LITERATURE_US} 偏差={lit_diff:+.4f} μs/日 {'过' if abs(lit_diff) < GPS_LIT_DIFF_TOL_US else '超差'}")
    if abs(lit_diff) >= GPS_LIT_DIFF_TOL_US:
        failures.append("GPS 对文献偏差超 0.1 μs/日")

    # ── 第 1 条：derivation.json 四段（以 GPS 为示范星）逐项比 ──
    gps = sats["gps"]
    gps_r = gps["orbit"]["a"] * 1000.0
    gps_v = gps["orbit"]["speedKms"] * 1000.0
    g_sr, g_gr, g_ecc, g_net = clock_effects(gps_r, gps_v, gps["orbit"]["e"], gm, r_earth_m, c)
    expect = {1: 0.0, 2: g_sr, 3: g_gr, 4: g_net}
    for stage in deriv["stages"]:
        idx = stage["index"]
        data_v = stage["valueUsPerDay"]
        calc_v = expect[idx]
        re = rel_err(data_v, calc_v)
        ok = idx == 1 or re <= REL_TOL or abs(data_v - calc_v) <= ABS_FLOOR_US
        rows.append(f"[第1条] derivation 段{idx} 数据包={data_v:10.4f} 复算={calc_v:10.4f} 相对误差 {re:.6f} {'过' if ok else '超差'}")
        if not ok:
            failures.append(f"derivation 段{idx} 复算超差")

    # ── 第 3 条：地球仪锚点半径比 ──
    targets = {"iss": 1.06, "gps": 4.2, "beidou_geo": 6.6}
    anchor_by = {a["id"]: a for a in anchor["satellites"]}
    for sid, target in targets.items():
        a_km = sats[sid]["orbit"]["a"]
        ratio_data = anchor_by[sid]["orbitRadiusInEarthRadii"]
        ratio_calc = a_km / const["R_EQUATOR_KM"]
        diff_target = ratio_data - target
        rows.append(f"[第3条] {sid:14s} 数据包半径比={ratio_data:.4f} 由 a/R⊕ 复算={ratio_calc:.4f} 对立项目标 {target} 差={diff_target:+.4f} R⊕")
        if abs(ratio_calc - ratio_data) > 0.005:
            failures.append(f"{sid} 锚点半径比与轨道半径不自洽")

    # ── 第 4 条：lab 96 点扫描复算 + 临界高度二分 ──
    pts = lab["points"]
    rows.append(f"[第4条] lab 扫描点数={len(pts)}（立项要求 96）")
    if len(pts) != 96:
        failures.append("lab 扫描点数非 96")
    worst_pt = 0.0
    for p in pts:
        sr, gr, _, net = clock_effects(
            (r_earth_m / 1000.0 + p["altitudeKm"]) * 1000.0,
            math.sqrt(gm / ((r_earth_m / 1000.0 + p["altitudeKm"]) * 1000.0)),
            0.0, gm, r_earth_m, c)
        for label, data_v, calc_v in (("SR", p["srUsPerDay"], sr), ("GR", p["grUsPerDay"], gr),
                                      ("net", p["netUsPerDay"], net)):
            re = rel_err(data_v, calc_v)
            worst_pt = max(worst_pt, re)
            if re > REL_TOL and abs(data_v - calc_v) > ABS_FLOOR_US:
                failures.append(f"lab 点 {p['altitudeKm']}km {label} 超差")
    rows.append(f"[第4条] lab 96 点 SR/GR/net 复算最大相对误差 {worst_pt:.6f}")

    lo, hi = 200.0, 42000.0
    for _ in range(60):
        mid = (lo + hi) / 2.0
        if net_at(mid, gm, r_earth_m, c) < 0.0:
            lo = mid
        else:
            hi = mid
    bisect = (lo + hi) / 2.0
    analytic = const["R_EQUATOR_KM"] / 2.0
    cp = lab["criticalPoint"]
    diff_bisect = bisect - cp["altitudeKm"]
    diff_analytic = cp["altitudeKm"] - analytic
    rows.append(f"[第4条] 临界高度 数据包二分={cp['altitudeKm']:.3f} 脚本独立二分={bisect:.3f} 解析解 R⊕/2={analytic:.3f} km；对解析差={diff_analytic:+.3f} km")
    if abs(diff_analytic) >= CRITICAL_TOL_KM:
        failures.append("临界高度与解析解差超 1 km")

    # ── 第 5 条（数据侧）：星下点逐点对拍 + 可见性圈半径复算 ──
    omega_e = const["OMEGA_E"]
    track_by = {t["id"]: t for t in track["satellites"]}
    rows.append("[第5条·星下点] 独立由 satellites.json 轨道根数重算，逐点比对 ground_track.json（容差 0.01°，经度按短弧折回）")
    worst_track = 0.0
    worst_fp_rel = 0.0
    for sid, s in sats.items():
        t = track_by[sid]
        orbit = s["orbit"]
        r_m = orbit["a"] * 1000.0
        n_mean = math.sqrt(gm / r_m ** 3)
        inc_rad = math.radians(orbit["i"])
        pts = t["subsats"]
        n = len(pts)
        if n != 120:
            failures.append(f"{sid} 星下点点数非 120")
        max_lat = max_lng = 0.0
        bad_points: list[tuple[int, str]] = []
        for k, p in enumerate(pts):
            calc_lat, calc_lng = subsat_independent(r_m, n_mean, inc_rad, p["tOffsetSec"], omega_e)
            d_lat = abs(calc_lat - p["lat"])
            d_lng = abs(wrap180(calc_lng - p["lng"]))
            max_lat = max(max_lat, d_lat)
            max_lng = max(max_lng, d_lng)
            if d_lat >= TRACK_TOL_DEG or d_lng >= TRACK_TOL_DEG:
                bad_points.append((k,
                    f"    超差 {sid} 点序 {k}：数据包 lat={p['lat']:.6f} lng={p['lng']:.6f}；"
                    f"复算 lat={calc_lat:.6f} lng={calc_lng:.6f}（纬差 {d_lat:.5f}°，经差 {d_lng:.5f}°）"))
        worst_track = max(worst_track, max_lat, max_lng)
        rows.append(f"[第5条·星下点] {sid:14s} 点数={n} 最大纬差={max_lat:.6f}° 最大经差={max_lng:.6f}°")
        for k, line in bad_points:
            rows.append(line)
            failures.append(f"{sid} 星下点第 {k} 点超差")

        fp_calc_km, rho_calc = footprint_independent(r_m, r_earth_m)
        fp_data = t["footprintRadiusKm"]
        fp_rel = rel_err(fp_data, fp_calc_km)
        worst_fp_rel = max(worst_fp_rel, fp_rel)
        angle_data = t["footprintCentralAngleRad"]
        rows.append(f"[第5条·可见性圈] {sid:14s} 数据包半径={fp_data:.3f} km 复算={fp_calc_km:.3f} km "
                    f"相对误差={fp_rel:.6f}；中央角数据包={angle_data:.6f} rad 复算={rho_calc:.6f} rad")
        if fp_rel >= FOOTPRINT_REL_TOL:
            failures.append(f"{sid} 可见性圈半径相对误差超 0.005 阈值")
    rows.append(f"[第5条·星下点] 六星逐点最大经纬度偏差 {worst_track:.6f}°；可见性圈半径最大相对误差 {worst_fp_rel:.6f}")

    print("\n".join(rows))
    if failures:
        print("\n核单结论：存在超差项 →")
        for f in failures:
            print("  - " + f)
        return 1
    print("\n核单结论：第 1/2/3/4 条数值侧与第 5 条数据侧星下点/可见性圈均落在硬线容差内；"
          "第 5 条端到端三视角闭回、第 6 条触屏降级为 R4 接线项，见核单报告。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
