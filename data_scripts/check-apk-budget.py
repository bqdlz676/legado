#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""D24 / F-05 包体棘轮门禁：APK 体积「只许降不许升」，160 MiB 仅作目标值（2026-12-16 用户口令放宽至 160 MiB）。

规格回源：
  - docs/落文-模块契约索引.md:219：「③包体积内置 ≤160MiB 硬上限（超出须列明细说明砍哪个资源，
    按需下载资源不受限，F-05）」。
  - docs/落文-规格切片/切片-21-架构层.md:25：「内置体积（dex+so+assets+res 内置部分）≤160MiB」。

阶段口径（2026-12-15 SLIMGATE）：
  - 当前内置仍对照 160 MiB 预算，**本阶段不按 160 MiB 判失败**；160 MiB 只作为目标值打印差距。
  - 棘轮基线见 data_scripts/apk-budget-baseline.json：本次实测 APK 字节数高于基线（超容差）
    才失败；低于基线放行并提示更新基线；与基线持平（容差内）放行。
  - 2026-12-16 用户口令放宽至 160 MiB（=160×1024×1024=167,772,160 B）；等内置真正降到预算以内，再把本闸切成硬闸（本单不提前切）。

口径（本脚本只判 APK 文件字节数，不解包、不做内置/外置资源拆分）：
  - 同时打印十进制 MB（10^6）与二进制 MiB（2^20），两套换算并列，禁止只报一种单位。
  - 变体推断：路径含 release 记 release，否则记 debug；基线缺该变体时按「首见」放行并提示补登。
  - 纯标准库 + 读基线 JSON / stat APK；不依赖 gradle 产物之外的任何东西。

退出码（四态 0 PASS / 1 FAIL / 2 EMPTY / 3 ENV）：
  0  全部传入 APK 未高于棘轮基线（持平 / 低于 / 首见放行）
  1  存在 APK 高于基线（棘轮回涨），或被测文件 0 字节——验过且不合规
  2  EMPTY：未提供 APK 路径（空集，没有可验对象）
  3  ENV：APK 文件缺失 / 路径不是文件——输入错误，验不了（与「回涨」区分，
     禁止把缺包当成不达标，也不许按空集放行）

用法：
  python3 data_scripts/check-apk-budget.py <apk路径> [apk路径...]
  python3 data_scripts/check-apk-budget.py --selftest
  python3 data_scripts/check-apk-budget.py --baseline <基线json路径> <apk路径...>
"""
from __future__ import annotations

import argparse
import json
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BASELINE_PATH = ROOT / "data_scripts" / "apk-budget-baseline.json"
TARGET_BUDGET_BYTES = 160 * 1024 * 1024  # 160 MiB（=167,772,160 B）；2026-12-16 用户口令放宽至 160 MiB，目标值，本阶段不据此判失败
DEFAULT_EPSILON_BYTES = 65536  # 元数据漂移容差（64 KiB）


def humanize(size: int) -> tuple[str, str]:
    """返回 (十进制 MB, 二进制 MiB) 两串；换算系数写死，不估算。"""
    mb_dec = size / 1_000_000
    mib = size / 1_048_576
    return "%.2f MB(10^6)" % mb_dec, "%.2f MiB(2^20)" % mib


def infer_variant(apk: Path) -> str:
    """按路径粗分 debug / release；release 命中 releaseA/releaseB 等后缀也归 release。"""
    return "release" if "release" in str(apk).lower() else "debug"


def load_baseline(path: Path) -> dict:
    """读棘轮基线；缺件 / 畸形 JSON 回落空基线（不抛穿透），调用方按首见放行。"""
    if not path.is_file():
        return {}
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
        return data if isinstance(data, dict) else {}
    except (OSError, ValueError):
        return {}


def judge_apk(apk: Path, baseline: dict) -> dict:
    """判单个 APK。返回 dict：path / bytes / verdict / reasons / variant / target。
    0 字节按 FAIL（ZERO_BYTE）：空包不构成达标证据。"""
    variant = infer_variant(apk)
    target = int(baseline.get("target_budget_bytes") or TARGET_BUDGET_BYTES)
    epsilon = int(baseline.get("ratchet_epsilon_bytes") or DEFAULT_EPSILON_BYTES)
    apk_base = (baseline.get("apk") or {}).get(variant)
    if apk_base is None:
        apk_base = (baseline.get("apk") or {}).get("default")

    res = {
        "path": str(apk), "bytes": 0, "verdict": "FAIL", "reasons": [],
        "variant": variant, "target": target, "baseline": apk_base, "epsilon": epsilon,
    }
    if not apk.exists():
        res["reasons"].append("NO_FILE: 文件不存在")
        return res
    if not apk.is_file():
        res["reasons"].append("NOT_FILE: 路径不是文件")
        return res
    size = apk.stat().st_size
    res["bytes"] = size
    mb, mib = humanize(size)
    res["mb_dec"], res["mib"] = mb, mib
    if size == 0:
        res["reasons"].append("ZERO_BYTE: APK 0 字节")
        return res

    if apk_base is None:
        # 首见变体：无基线可比，放行但提示补登；不许把缺基线当成达标证据。
        res["verdict"] = "PASS"
        res["reasons"].append(
            "NO_BASELINE: 基线无 %s 条目，首见放行；请在基线文件补登该变体实测字节数" % variant)
    elif size > int(apk_base) + epsilon:
        over = size - int(apk_base)
        res["reasons"].append(
            "RATCHET_REGRESSED: 高于基线 %d B（基线 %d B / 实测 %d B；容差 %d B）"
            % (over, int(apk_base), size, epsilon))
    elif size < int(apk_base) - epsilon:
        down = int(apk_base) - size
        res["verdict"] = "PASS"
        res["reasons"].append(
            "BELOW_BASELINE: 低于基线 %d B；可把基线更新为本次实测值（棘轮只降不许升）" % down)
    else:
        res["verdict"] = "PASS"
        res["reasons"].append(
            "WITHIN_EPSILON: 与基线偏差在容差 %d B 内（基线 %d B / 实测 %d B）"
            % (epsilon, int(apk_base), size))

    gap = target - size
    res["gap"] = gap
    return res


def format_line(res: dict) -> str:
    target = res["target"]
    gap = res.get("gap")
    gap_text = ""
    if gap is not None:
        if gap >= 0:
            gap_text = "；距 160 MiB 目标还差 %.2f MiB" % (gap / 1_048_576)
        else:
            gap_text = "；超出 160 MiB 目标 %.2f MiB（目标值未切硬闸）" % (-gap / 1_048_576)
    head = "%s %s：%d B（%s / %s）[变体 %s]" % (
        res["verdict"], res["path"], res["bytes"],
        res.get("mb_dec", "-"), res.get("mib", "-"), res["variant"])
    base = res.get("baseline")
    base_text = "；基线 %s" % ("%d B" % base if base is not None else "无")
    return head + base_text + "；" + "；".join(res["reasons"]) + gap_text


def _sparse(path: Path, size: int) -> None:
    """落稀疏文件：seek 到 size 后写零字节占位，不实际分配 24/26MB 数据。"""
    with open(path, "wb") as fh:
        fh.truncate(size)


def _write_fixture_baseline(tmp: Path, debug_bytes: int, epsilon: int = 0) -> Path:
    """自测用临时基线：只登记 debug 一个变体。"""
    bl = {
        "target_budget_bytes": TARGET_BUDGET_BYTES,
        "ratchet_epsilon_bytes": epsilon,
        "apk": {"debug": debug_bytes},
    }
    p = tmp / "baseline.json"
    p.write_text(json.dumps(bl), encoding="utf-8")
    return p


def selftest() -> int:
    """双向自测：低于基线 PASS；高于基线 FAIL；缺变体首见放行；缺失文件 ENV；空集 EMPTY。
    稀疏文件不实际分配大段数据；不依赖真实 APK。"""
    tmp = Path(tempfile.mkdtemp(prefix="apk-budget-selftest-"))
    try:
        base_bytes = 24 * 1024 * 1024
        baseline_path = _write_fixture_baseline(tmp, base_bytes)
        baseline = load_baseline(baseline_path)

        good = tmp / "good-debug.apk"
        _sparse(good, 20 * 1024 * 1024)  # 低于基线
        bad = tmp / "bad-debug.apk"
        _sparse(bad, 26 * 1024 * 1024)   # 高于基线
        rel = tmp / "rel-release.apk"
        _sparse(rel, 26 * 1024 * 1024)   # release 无基线 → 首见放行

        r_good = judge_apk(good, baseline)
        r_bad = judge_apk(bad, baseline)
        r_rel = judge_apk(rel, baseline)
        assert r_good["verdict"] == "PASS" and any("BELOW_BASELINE" in x for x in r_good["reasons"]), \
            "20MiB 应低于基线 PASS：%s" % r_good
        assert r_bad["verdict"] == "FAIL" and any("RATCHET_REGRESSED" in x for x in r_bad["reasons"]), \
            "26MiB 应高于基线 FAIL：%s" % r_bad
        assert r_rel["verdict"] == "PASS" and any("NO_BASELINE" in x for x in r_rel["reasons"]), \
            "release 无基线应首见放行：%s" % r_rel
        print("[selftest] 低于基线 PASS / 高于基线 FAIL / 缺变体首见放行 通路 OK")

        r_missing = judge_apk(tmp / "nope.apk", baseline)
        assert r_missing["reasons"] == ["NO_FILE: 文件不存在"], r_missing
        print("[selftest] 缺失文件判 NO_FILE（退出码 3 ENV 通路）OK")

        # 容差自检：基线 ±epsilon 内判持平，+epsilon+1 才记回涨。
        eps = 64 * 1024
        baseline_eps = load_baseline(_write_fixture_baseline(tmp, base_bytes, eps))
        edge_hi = tmp / "hi.apk"
        _sparse(edge_hi, base_bytes + eps + 1)
        edge_eq = tmp / "eq.apk"
        _sparse(edge_eq, base_bytes + eps)
        assert judge_apk(edge_hi, baseline_eps)["verdict"] == "FAIL"
        assert judge_apk(edge_eq, baseline_eps)["verdict"] == "PASS"
        print("[selftest] 容差边界：=基线+eps PASS、+eps+1B FAIL 通路 OK")

        print("SELFTEST: PASS（夹具：低于基线过 / 高于基线红 / 缺变体放行 / 缺失 ENV / 容差边界正确）")
        return 0
    finally:
        import shutil
        shutil.rmtree(tmp, ignore_errors=True)


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description="D24/F-05 APK 包体棘轮门禁（只许降不许升；160 MiB 为目标值）")
    ap.add_argument("apks", nargs="*", help="被测 APK 路径（可多个）")
    ap.add_argument("--baseline", type=Path, default=BASELINE_PATH,
                    help="棘轮基线 JSON 路径，默认 data_scripts/apk-budget-baseline.json")
    ap.add_argument("--budget-bytes", type=int, default=TARGET_BUDGET_BYTES,
                    help="兼容旧入参：目标预算字节数，默认 160*1024*1024（仅作目标值显示，不据此判失败）")
    ap.add_argument("--selftest", action="store_true")
    args = ap.parse_args(argv)

    if args.selftest:
        return selftest()

    if not args.apks:
        print("EMPTY: 未提供 APK 路径（空集不判 PASS；--selftest 跑夹具自测）")
        return 2

    baseline = load_baseline(args.baseline)
    if not baseline:
        print("WARN: 基线 %s 缺件或畸形，本轮回退为「无基线可比」口径；不据此判失败" % args.baseline)
    # 目标值允许被旧入参覆盖；棘轮比较只认基线文件。
    baseline.setdefault("target_budget_bytes", args.budget_bytes)

    bad = 0
    missing = 0
    below = 0
    for raw in args.apks:
        apk = Path(raw)
        res = judge_apk(apk, baseline)
        print(format_line(res))
        tag = res["reasons"][0].split(":")[0] if res["reasons"] else ""
        if tag in ("NO_FILE", "NOT_FILE"):
            # ENV(rc=3)：文件缺失/路径不是文件——拿不到可验对象，验不了，不许按空集放行。
            missing += 1
        elif res["verdict"] != "PASS":
            # FAIL(rc=1)：文件在且可读，0 字节或棘轮回涨——验过且不合规。
            bad += 1
        elif any("BELOW_BASELINE" in x for x in res["reasons"]):
            below += 1
    if missing:
        print("APK-BUDGET: ENV（%d 个文件缺失/非文件；%d 个棘轮回涨）" % (missing, bad))
        return 3
    if bad:
        print("APK-BUDGET: FAIL（%d 个 APK 高于棘轮基线；%d 个通过）" % (bad, len(args.apks) - bad))
        return 1
    print("APK-BUDGET: PASS（%d 个 APK 未高于基线；%d 个低于基线可考虑更新基线；160 MiB 目标仅参考）"
          % (len(args.apks), below))
    return 0


if __name__ == "__main__":
    sys.exit(main())
