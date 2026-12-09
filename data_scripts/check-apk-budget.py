#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""D24 / F-05 包体预算门禁：APK 内置体积 ≤60 MiB 上限（数据包分层契约 2026-12-03）。

规格回源（按时间取最新，冲突以后者为准）：
  - docs/契约-数据包分层-60MiB-20261203.md:5：「包体上限 60 MiB（作废 25 MB 一套红线）。
    安装包只装能开机、能翻一页、能查一个字的最小内核，其余全部走数据包」。
  - 同文:17：60 MiB 里 assets 预算 30 MiB，dex + Compose + 原生库留 30 MiB。
  - 同文:7：「不许为了塞进包砍表。任何一档超预算，答案都是拆包，不是删数据」。
  - 旧口径 25 MB 见 docs/落文-模块契约索引.md:219 与 切片-21:25，已被上述契约作废；
    作废原因是 25 MB 装不下「字符层 9.2 MiB + 日历/星宿/专题 + Compose 运行时」，
    强行压到 25 MB 只能砍数据或砍功能，两条都违反项目红线。

口径（本脚本只判 APK 文件字节数，不解包、不做内置/外置资源拆分）：
  - 预算 = 60 * 1024 * 1024 字节（60 MiB，契约第一节）。
  - 同时打印十进制 MB（10^6）与二进制 MiB（2^20），两套换算并列，禁止只报一种单位。
  - 本脚本只度量「出包产物 APK 文件本身」；内置/按需下载的资源级拆分清单是 D24 DoD-3 的
    另一项义务（切片:25/:26），不在本脚本职责内。

退出码（四态 0 PASS / 1 FAIL / 2 EMPTY / 3 ENV）：
  0  全部传入 APK ≤ 预算
  1  存在 APK 超预算（或被测文件 0 字节）——验过且不合规
  2  EMPTY：未提供 APK 路径（空集，没有可验对象）
  3  ENV：APK 文件缺失 / 路径不是文件——输入错误，验不了（与「超预算」区分，
     禁止把缺包当成不达标，也不许按空集放行）

用法：
  python3 data_scripts/check-apk-budget.py <apk路径> [apk路径...]
  python3 data_scripts/check-apk-budget.py --selftest
"""
import argparse
import os
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BUDGET_BYTES = 60 * 1024 * 1024  # 60 MiB：数据包分层契约 2026-12-03 第一节，已作废 25 MiB 旧红线


def humanize(size: int) -> tuple[str, str]:
    """返回 (十进制 MB, 二进制 MiB) 两串；换算系数写死，不估算。"""
    mb_dec = size / 1_000_000
    mib = size / 1_048_576
    return "%.2f MB(10^6)" % mb_dec, "%.2f MiB(2^20)" % mib


def judge_apk(apk: Path, budget: int) -> dict:
    """判单个 APK。返回 dict：path / bytes / verdict / reasons。
    0 字节按 FAIL（ZERO_BYTE）：空包不构成达标证据。"""
    res = {"path": str(apk), "bytes": 0, "verdict": "FAIL", "reasons": []}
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
    if size <= budget:
        res["verdict"] = "PASS"
    else:
        over = size - budget
        res["reasons"].append("OVER_BUDGET: 超预算 %d B（%.2f MB / %.2f MiB）"
                              % (over, over / 1_000_000, over / 1_048_576))
    return res


def format_line(res: dict, budget: int) -> str:
    if res["verdict"] == "PASS":
        return "PASS %s：%d B（%s / %s）≤ 预算 %d B（25 MiB）" % (
            res["path"], res["bytes"], res.get("mb_dec", "-"), res.get("mib", "-"), budget)
    return "FAIL %s：%d B（%s / %s）；%s" % (
        res["path"], res["bytes"], res.get("mb_dec", "-"), res.get("mib", "-"),
        "；".join(res["reasons"]))


def _sparse(path: Path, size: int) -> None:
    """落稀疏文件：seek 到 size 后写零字节占位，不实际分配 24/26MB 数据。"""
    with open(path, "wb") as fh:
        fh.truncate(size)


def selftest() -> int:
    """双向自测：59MiB 稀疏假文件 PASS；61MiB 稀疏假文件 FAIL；缺失文件退出码 3（ENV）。
    稀疏文件不实际分配 59/61MB 数据；不依赖真实 APK。夹具按 60 MiB 预算两侧各留 1 MiB 余量。"""
    tmp = Path(tempfile.mkdtemp(prefix="apk-budget-selftest-"))
    try:
        good = tmp / "good.apk"
        _sparse(good, 59 * 1024 * 1024)  # 59 MiB < 60 MiB
        bad = tmp / "bad.apk"
        _sparse(bad, 61 * 1024 * 1024)   # 61 MiB > 60 MiB

        r_good = judge_apk(good, BUDGET_BYTES)
        r_bad = judge_apk(bad, BUDGET_BYTES)
        assert r_good["verdict"] == "PASS", "59MiB 假文件应 PASS：%s" % r_good
        assert r_bad["verdict"] == "FAIL" and any("OVER_BUDGET" in x for x in r_bad["reasons"]), \
            "61MiB 假文件应 FAIL 且带 OVER_BUDGET：%s" % r_bad
        print("[selftest] 59MiB 稀疏夹具 PASS；61MiB 稀疏夹具 FAIL（OVER_BUDGET）通路 OK")

        r_missing = judge_apk(tmp / "nope.apk", BUDGET_BYTES)
        assert r_missing["reasons"] == ["NO_FILE: 文件不存在"], r_missing
        print("[selftest] 缺失文件判 NO_FILE（退出码 3 ENV 通路）OK")

        # 换算自检：60MiB 边界值两侧各取 1B，分界判定正确。
        edge_lo = tmp / "lo.apk"
        _sparse(edge_lo, BUDGET_BYTES)
        edge_hi = tmp / "hi.apk"
        _sparse(edge_hi, BUDGET_BYTES + 1)
        assert judge_apk(edge_lo, BUDGET_BYTES)["verdict"] == "PASS"
        assert judge_apk(edge_hi, BUDGET_BYTES)["verdict"] == "FAIL"
        print("[selftest] 边界值：=25MiB PASS、+1B FAIL 通路 OK")
        print("SELFTEST: PASS（3 组夹具：59MiB 过 / 61MiB 红 / 缺失文件 NO_FILE；边界 ±1B 正确）")
        return 0
    finally:
        import shutil
        shutil.rmtree(tmp, ignore_errors=True)


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description="D24/F-05 APK 包体 ≤25MiB 预算门禁")
    ap.add_argument("apks", nargs="*", help="被测 APK 路径（可多个）")
    ap.add_argument("--budget-bytes", type=int, default=BUDGET_BYTES,
                    help="预算字节数，默认 25*1024*1024")
    ap.add_argument("--selftest", action="store_true")
    args = ap.parse_args(argv)

    if args.selftest:
        return selftest()

    if not args.apks:
        print("EMPTY: 未提供 APK 路径（空集不判 PASS；--selftest 跑夹具自测）")
        return 2

    budget = args.budget_bytes
    bad = 0
    missing = 0
    for raw in args.apks:
        apk = Path(raw)
        res = judge_apk(apk, budget)
        print(format_line(res, budget))
        tag = res["reasons"][0].split(":")[0] if res["reasons"] else ""
        if tag in ("NO_FILE", "NOT_FILE"):
            # ENV(rc=3)：文件缺失/路径不是文件——拿不到可验对象，验不了，不许按空集放行。
            missing += 1
        elif res["verdict"] != "PASS":
            # FAIL(rc=1)：文件在且可读，0 字节或超预算——验过且不合规。
            bad += 1
    if missing:
        print("APK-BUDGET: ENV（%d 个文件缺失/非文件；%d 个超预算）" % (missing, bad))
        return 3
    if bad:
        print("APK-BUDGET: FAIL（%d 个 APK 超 25MiB 预算；%d 个通过）" % (bad, len(args.apks) - bad))
        return 1
    print("APK-BUDGET: PASS（%d 个 APK 均 ≤ 25MiB / %d B）" % (len(args.apks), budget))
    return 0


if __name__ == "__main__":
    sys.exit(main())
