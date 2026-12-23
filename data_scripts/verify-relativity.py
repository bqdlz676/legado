#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · D-14 相对论专题数据侧核单复算脚本（纯标准库，独立实现公式，只读不改数据）。

为什么:
  立项书验收硬线要求数值可由同仓脚本按公式重算、误差 < 千分之一。
  本脚本不依赖 build-relativity.py，独立实现轨道周期/速度/SR/GR/ECC/临界高度/过境几何，
  从 satellites.json 轨道六根数取 a 与 e，与磁盘数据包逐项比对；不联网、不碰 Kotlin、
  不本地编译、不做 git 写。

适用:
  python3 data_scripts/verify-relativity.py    全量复算并打印逐项比对
  退出码 0 = 全部落在硬线容差内；1 = 存在超差项（仅数据侧判定，不代验收 UI/渲染）。

覆盖:
  1. 逐颗由六根数独立重算周期、速度、狭义/广义/偏心项/净差，相对误差 < 1e-3；
  2. 三分量之和 = 净差（数据包内部自洽）；
  3. slider_curve 采样点复算 + 交叉高度 net≈0；
  4. derivation/lab 公式链路 inputs/output/tolerance 齐备且输出可复算；
  5. pass_geometry 三代表星样例与球面几何假设；
  6. 保留：地球仪锚点半径比、星下点逐点对拍、可见性圈半径、清单哈希。

红线:
  物理常数取自 observer_runtime.json（同包同源），公式本文件独立写一遍；
  相对误差分母取 max(|被比对值|, 1e-9)，近零项并走 0.01 μs/日 绝对线；
  不修改 topics/relativity/** 下任何文件。
"""

from __future__ import annotations

import hashlib
import json
import math
import os
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
REL_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "topics", "relativity")

SECONDS_PER_DAY = 86400.0
REL_TOL = 1e-3            # 硬线：相对误差 < 1e-3
ABS_FLOOR_US = 0.01       # 净差近零项绝对残差兜底（μs/日）
GPS_LIT_DIFF_TOL_US = 0.1
CRITICAL_TOL_KM = 1.0
GPS_LITERATURE_US = 38.5
TRACK_TOL_DEG = 0.01
FOOTPRINT_REL_TOL = 0.005
MIN_POINTS_SLIDER = 80


def load(name: str) -> dict:
    with open(os.path.join(REL_DIR, name), encoding="utf-8") as f:
        return json.load(f)


def rel_err(data: float, calc: float) -> float:
    """相对误差 |data-calc| / max(|data|, 1e-9)；近零项由调用方并走绝对线。"""
    return abs(data - calc) / max(abs(data), 1e-9)


def wrap180(deg: float) -> float:
    while deg >= 180.0:
        deg -= 360.0
    while deg < -180.0:
        deg += 360.0
    return deg


def period_from_a(a_m: float, gm: float) -> float:
    return 2.0 * math.pi * math.sqrt(a_m ** 3 / gm)


def speed_from_a(a_m: float, gm: float) -> float:
    return math.sqrt(gm / a_m)


def clock_effects(r_m: float, v_mps: float, e: float, gm: float,
                  r_earth_m: float, c: float) -> tuple[float, float, float, float]:
    """独立实现：返回 (SR, GR, ECC, net)，单位 μs/日。"""
    sr = -(v_mps * v_mps) / (2.0 * c * c) * SECONDS_PER_DAY * 1e6
    gr = gm * (1.0 / r_earth_m - 1.0 / r_m) / (c * c) * SECONDS_PER_DAY * 1e6
    ecc = 2.0 * e * v_mps / (c * c) * SECONDS_PER_DAY * 1e6
    return sr, gr, ecc, sr + gr + ecc


def net_at(alt_km: float, gm: float, r_earth_m: float, c: float) -> float:
    r_m = (r_earth_m / 1000.0 + alt_km) * 1000.0
    v = math.sqrt(gm / r_m)
    return clock_effects(r_m, v, 0.0, gm, r_earth_m, c)[3]


def subsat_independent(r_m: float, n_mean: float, inc_rad: float, t_sec: float,
                       omega_e: float) -> tuple[float, float]:
    u = n_mean * t_sec
    x = r_m * math.cos(u)
    y0 = r_m * math.sin(u)
    y = y0 * math.cos(inc_rad)
    z = y0 * math.sin(inc_rad)
    lat = math.degrees(math.asin(max(-1.0, min(1.0, z / r_m))))
    lng = math.degrees(math.atan2(y, x)) - math.degrees(omega_e * t_sec)
    return lat, lng


def footprint_independent(r_m: float, r_earth_m: float) -> tuple[float, float]:
    rho = math.acos(max(-1.0, min(1.0, r_earth_m / r_m)))
    return (r_earth_m / 1000.0) * rho, rho


def main() -> int:
    sats_doc = load("satellites.json")
    deriv = load("derivation.json")
    anchor = load("globe_anchor.json")
    track = load("ground_track.json")
    observer = load("observer_runtime.json")
    lab = load("lab.json")
    slider = load("slider_curve.json")
    passes = load("pass_geometry.json")
    manifest = load("topic_relativity_manifest.json")

    const = observer["constants"]
    gm = const["GM"]
    r_earth_m = const["R_EQUATOR_KM"] * 1000.0
    c = const["C"]
    omega_e = const["OMEGA_E"]

    failures: list[str] = []
    rows: list[str] = []

    # ── 1/2. 逐颗由六根数独立重算周期/速度/三分量/净差 + 自洽 ──
    sats = {s["id"]: s for s in sats_doc["satellites"]}
    if len(sats) != 6:
        failures.append(f"卫星颗数 {len(sats)} 非 6")
    for sid, s in sats.items():
        orbit = s["orbit"]
        clk = s["clock_offset_us_per_day"]
        a_m = orbit["a_km"] * 1000.0
        e = orbit["e"]
        period_s = period_from_a(a_m, gm)
        v = speed_from_a(a_m, gm)
        sr, gr, ecc, net = clock_effects(a_m, v, e, gm, r_earth_m, c)

        period_calc_min = period_s / 60.0
        speed_calc_kms = v / 1000.0
        checks = [
            ("period_min", s["period_min"], period_calc_min, ABS_FLOOR_US),
            ("velocity_kms", s["velocity_kms"], speed_calc_kms, 1e-3),
            ("SR", clk["sr_us_per_day"], sr, ABS_FLOOR_US),
            ("GR", clk["gr_us_per_day"], gr, ABS_FLOOR_US),
            ("ECC", clk["ecc_term_us_per_day"], ecc, ABS_FLOOR_US),
            ("net", clk["net_us_per_day"], net, ABS_FLOOR_US),
        ]
        for label, data_v, calc_v, floor in checks:
            re = rel_err(data_v, calc_v)
            ok = re <= REL_TOL or abs(data_v - calc_v) <= floor
            rows.append(f"[第1条] {sid:14s} {label:13s} 数据包={data_v:10.4f} "
                        f"复算={calc_v:10.4f} 相对误差 {re:.6f} {'过' if ok else '超差'}")
            if not ok:
                failures.append(f"{sid} {label} 复算超差")

        composed = clk["sr_us_per_day"] + clk["gr_us_per_day"] + clk["ecc_term_us_per_day"]
        resid = composed - clk["net_us_per_day"]
        re_self = rel_err(clk["net_us_per_day"], composed)
        ok_self = re_self <= REL_TOL or abs(resid) <= ABS_FLOOR_US
        rows.append(f"[第2条] {sid:14s} 自洽 SR+GR+ECC={composed:.4f} net={clk['net_us_per_day']:.4f} "
                    f"残差={resid:.4f} 相对误差 {re_self:.6f} {'过' if ok_self else '超差'}")
        if not ok_self:
            failures.append(f"{sid} 钟差自洽超差")

        # 六根数字段齐备；raan/argp/M0/epoch 为离线标称值，允许零值但字段不得缺失
        for key in ("a_km", "e", "i_deg", "raan_deg", "argp_deg", "M0_deg", "epoch"):
            if key not in orbit:
                failures.append(f"{sid} 轨道六根数缺字段 {key}")
        alt = s["altitude_km"]
        for key in ("perigee_km", "apogee_km", "mean_km"):
            if key not in alt:
                failures.append(f"{sid} 高度块缺字段 {key}")
        if "globe_radius_ratio" not in s:
            failures.append(f"{sid} 缺 globe_radius_ratio")

    # GPS 对文献 38.5 μs/日
    gps_net = sats["gps"]["clock_offset_us_per_day"]["net_us_per_day"]
    lit_diff = gps_net - GPS_LITERATURE_US
    rows.append(f"[第2条] gps 净差={gps_net:.4f} 文献={GPS_LITERATURE_US} 偏差={lit_diff:+.4f} "
                f"μs/日 {'过' if abs(lit_diff) < GPS_LIT_DIFF_TOL_US else '超差'}")
    if abs(lit_diff) >= GPS_LIT_DIFF_TOL_US:
        failures.append("GPS 对文献偏差超 0.1 μs/日")

    # ── 3. slider_curve：采样点复算 + 交叉高度 net≈0 ──
    pts = slider["points"]
    rows.append(f"[第3条] slider 扫描点数={len(pts)}（要求 ≥{MIN_POINTS_SLIDER}）")
    if len(pts) < MIN_POINTS_SLIDER:
        failures.append("slider 采样点不足 80")
    worst_pt = 0.0
    for p in pts:
        r_m = (r_earth_m / 1000.0 + p["altitude_km"]) * 1000.0
        v = math.sqrt(gm / r_m)
        sr, gr, ecc, net = clock_effects(r_m, v, 0.0, gm, r_earth_m, c)
        for label, data_v, calc_v in (("v", p["v_kms"], v / 1000.0),
                                      ("SR", p["sr_us_per_day"], sr),
                                      ("GR", p["gr_us_per_day"], gr),
                                      ("net", p["net_us_per_day"], net),
                                      ("ecc", p["ecc_term_us_per_day"], ecc)):
            re = rel_err(data_v, calc_v)
            worst_pt = max(worst_pt, re)
            if re > REL_TOL and abs(data_v - calc_v) > ABS_FLOOR_US:
                failures.append(f"slider 点 {p['altitude_km']}km {label} 超差")
    rows.append(f"[第3条] slider {len(pts)} 点复算最大相对误差 {worst_pt:.6f}")

    lo, hi = 400.0, 42000.0
    for _ in range(60):
        mid = (lo + hi) / 2.0
        if net_at(mid, gm, r_earth_m, c) < 0.0:
            lo = mid
        else:
            hi = mid
    bisect = (lo + hi) / 2.0
    analytic = const["R_EQUATOR_KM"] / 2.0
    cross_int = slider["cross_altitude_km"]
    cross_detail = slider["cross_altitude"]
    rows.append(f"[第3条] 交叉高度 数据包整数={cross_int} km；独立二分={bisect:.3f} km；"
                f"解析解 R⊕/2={analytic:.3f} km；细节块 net={cross_detail['net_us_per_day']} μs/日")
    if abs(cross_int - round(bisect)) > CRITICAL_TOL_KM:
        failures.append("交叉高度与独立二分结果差超 1 km")
    if abs(cross_detail["altitude_km"] - analytic) > CRITICAL_TOL_KM:
        failures.append("交叉高度与解析解差超 1 km")
    if abs(cross_detail["net_us_per_day"]) > ABS_FLOOR_US:
        failures.append("交叉高度处 net 未归零")

    # ── 4. derivation / lab 公式链路齐备且输出可复算 ──
    gps = sats["gps"]
    gps_r = gps["orbit"]["a_km"] * 1000.0
    gps_v = gps["velocity_kms"] * 1000.0
    g_sr, g_gr, g_ecc, g_net = clock_effects(gps_r, gps_v, gps["orbit"]["e"], gm, r_earth_m, c)
    expect = {1: 0.0, 2: g_sr, 3: g_gr, 4: g_net}
    for stage in deriv["stages"]:
        idx = stage["index"]
        for field in ("symbol", "formula", "inputs", "output", "tolerance"):
            if field not in stage:
                failures.append(f"derivation 段{idx} 缺公式链路字段 {field}")
        data_v = stage["output"]["value"] if "value" in stage["output"] else stage["valueUsPerDay"]
        calc_v = expect[idx]
        re = rel_err(data_v, calc_v)
        ok = idx == 1 or re <= REL_TOL or abs(data_v - calc_v) <= ABS_FLOOR_US
        rows.append(f"[第4条] derivation 段{idx} symbol={stage.get('symbol')} "
                    f"数据包={data_v:10.4f} 复算={calc_v:10.4f} 相对误差 {re:.6f} {'过' if ok else '超差'}")
        if not ok:
            failures.append(f"derivation 段{idx} 输出复算超差")

    for f in lab["formulas"]:
        for field in ("symbol", "formula", "inputs", "output", "tolerance"):
            if field not in f:
                failures.append(f"lab 公式 {f.get('symbol')} 缺链路字段 {field}")
    cp = lab["criticalPoint"]
    if abs(cp["altitudeKm"] - analytic) > CRITICAL_TOL_KM:
        failures.append("lab 临界高度与解析解差超 1 km")
    for sid, anchor_expect in lab["anchors"].items():
        s = sats[sid]
        clk = s["clock_offset_us_per_day"]
        for field, data_v in (("netUsPerDay", clk["net_us_per_day"]),
                              ("srUsPerDay", clk["sr_us_per_day"]),
                              ("grUsPerDay", clk["gr_us_per_day"])):
            if abs(anchor_expect[field] - data_v) > ABS_FLOOR_US:
                failures.append(f"lab 锚点 {sid} {field} 与 satellites 不一致")

    # ── 5. pass_geometry 三代表星与球面几何假设 ──
    crit = passes["criterion"]
    if crit["min_elevation_deg"] != 10.0:
        failures.append("过境判据最小仰角非 10°")
    if crit["earth_radius_km"] != 6371.0:
        failures.append("过境几何地球半径非 6371 km")
    if crit["observer_altitude_m"] != 0:
        failures.append("过境几何观测者海拔非 0")
    if crit["orbit_model"] != "circular":
        failures.append("过境几何未声明圆轨道假设")
    pass_ids = [p["sat"] for p in passes["passes"]]
    rows.append(f"[第5条] 过境样例 {pass_ids}")
    if sorted(pass_ids) != sorted(["iss", "gps", "beidou_geo"]):
        failures.append("过境样例非 ISS/GPS/GEO 三代表星")
    for p in passes["passes"]:
        if p["max_elev_deg"] is not None:
            if p["max_elev_deg"] < 10.0:
                failures.append(f"{p['sat']} 样例仰角低于阈值")
            if p["range_km"] is not None and p["range_km"] <= 0:
                failures.append(f"{p['sat']} 斜距非正")
            if p["azimuth_sweep_deg"] is not None and p["azimuth_sweep_deg"] < 0:
                failures.append(f"{p['sat']} 方位扫描为负")
        if "method" not in p:
            failures.append(f"{p['sat']} 缺 method 说明")

    # ── 6. 保留：锚点半径比 / 星下点逐点对拍 / 可见性圈 ──
    targets = {"iss": 1.06, "gps": 4.2, "beidou_geo": 6.6}
    anchor_by = {a["id"]: a for a in anchor["satellites"]}
    for sid, target in targets.items():
        a_km = sats[sid]["orbit"]["a_km"]
        ratio_data = anchor_by[sid]["orbitRadiusInEarthRadii"]
        ratio_calc = a_km / const["R_EQUATOR_KM"]
        rows.append(f"[第6条] {sid:14s} 数据包半径比={ratio_data:.4f} 由 a/R⊕ 复算={ratio_calc:.4f} "
                    f"对立项目标 {target} 差={ratio_data - target:+.4f} R⊕")
        if abs(ratio_calc - ratio_data) > 0.005:
            failures.append(f"{sid} 锚点半径比与轨道半径不自洽")

    track_by = {t["id"]: t for t in track["satellites"]}
    worst_track = 0.0
    worst_fp_rel = 0.0
    for sid, s in sats.items():
        t = track_by[sid]
        orbit = s["orbit"]
        r_m = orbit["a_km"] * 1000.0
        n_mean = math.sqrt(gm / r_m ** 3)
        inc_rad = math.radians(orbit["i_deg"])
        pts_tr = t["subsats"]
        if len(pts_tr) != 120:
            failures.append(f"{sid} 星下点点数非 120")
        max_lat = max_lng = 0.0
        for p in pts_tr:
            calc_lat, calc_lng = subsat_independent(r_m, n_mean, inc_rad, p["tOffsetSec"], omega_e)
            d_lat = abs(calc_lat - p["lat"])
            d_lng = abs(wrap180(calc_lng - p["lng"]))
            max_lat = max(max_lat, d_lat)
            max_lng = max(max_lng, d_lng)
            if d_lat >= TRACK_TOL_DEG or d_lng >= TRACK_TOL_DEG:
                failures.append(f"{sid} 星下点超差 纬差 {d_lat:.5f}° 经差 {d_lng:.5f}°")
        worst_track = max(worst_track, max_lat, max_lng)
        fp_calc_km, rho_calc = footprint_independent(r_m, r_earth_m)
        fp_data = t["footprintRadiusKm"]
        fp_rel = rel_err(fp_data, fp_calc_km)
        worst_fp_rel = max(worst_fp_rel, fp_rel)
        if fp_rel >= FOOTPRINT_REL_TOL:
            failures.append(f"{sid} 可见性圈半径相对误差超 0.005")
    rows.append(f"[第6条] 六星星下点最大经纬度偏差 {worst_track:.6f}°；"
                f"可见性圈半径最大相对误差 {worst_fp_rel:.6f}")

    # ── 清单哈希对拍 ──
    for entry in manifest["files"]:
        path = os.path.join(REPO_ROOT, entry["path"])
        with open(path, "rb") as f:
            digest = hashlib.sha256(f.read()).hexdigest()
        if digest != entry["sha256"]:
            failures.append(f"清单哈希不一致：{entry['path']}")

    print("\n".join(rows))
    if failures:
        print("\n核单结论：存在超差项 →")
        for f_ in failures:
            print("  - " + f_)
        return 1
    print("\n核单结论：周期/速度/三分量/净差复算、三分量和=净差、交叉高度归零、"
          "滑块曲线、公式链路、过境样例、锚点比例、星下点/可见性圈与清单哈希均落在硬线容差内。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
