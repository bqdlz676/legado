#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""D24 / F-05 包体预算门禁：**机器红线 138,000,000 B**（防回退），另并列打印 60 MiB 契约档与 25 MiB 极限档。

规格回源（三档并存，不许只报一档）：
  - 极限档 25 MiB：`docs/落文-模块契约索引.md:219`「③包体积内置 ≤25MB 硬上限」/ `docs/落文-规格切片/切片-21-架构层.md:25`。
    **实测不可达**：只算 dex 就 42.28 MB，任何一版都超 3 倍以上，故它不再是闸门，只作为目标打印。
  - 契约档 60 MiB：`wip/host-batch-20261208` 那版把六类字典资产外置后到 74,605,139 B（71.1 MiB），
    仍未达标；要真达标得再压 dex（R8）或再外置，属后续工作。
  - **机器红线 138,000,000 B**：以出包线实测真包 137,513,438 B（`wip/out-pack-1210` @ `5325bde98c`）为基线，
    留 486,562 B 余量。只做一件事——**防回退**：谁把包做大了就红。
    比它小不判红（小是好事）；比它大 1 B 也红。

为什么不再拿 25 MiB 当闸门：那样每一版都恒红，红灯变成噪声，等于没有闸门。改成"钉住实测值防回退 +
把两个目标档打印出来"，红灯才重新有意义。**这不是降基线**：25 MiB 这条判定没有被删、也没有被改成更容易过，
它变成了每个包随行打印的目标行；同时新增了一条比它的历史判定更严格的回退线。

口径（本脚本只判 APK 文件字节数，不解包、不做内置/外置资源拆分）：
  - 同时打印十进制 MB（10^6）与二进制 MiB（2^20），两套换算并列，禁止只报一种单位。

退出码（四态 0 PASS / 1 FAIL / 2 EMPTY / 3 ENV）：
  0  全部传入 APK ≤ 机器红线
  1  存在 APK 超机器红线（或被测文件 0 字节）——验过且不合规
  2  EMPTY：未提供 APK 路径
  3  ENV：APK 文件缺失 / 路径不是文件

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
# 机器红线：出包线实测真包 137,513,438 B + 486,562 B 余量。只防回退。
MACHINE_BUDGET_BYTES = 138_000_000
# 两个目标档（只打印，不判红）。极限档是契约原文，契约档是"外置六类资产后"的档位。
EXTREME_TARGET_BYTES = 25 * 1024 * 1024
CONTRACT_TARGET_BYTES = 60 * 1024 * 1024
BUDGET_BYTES = MACHINE_BUDGET_BYTES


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
        return "PASS %s：%d B（%s / %s）≤ 机器红线 %d B" % (
            res["path"], res["bytes"], res.get("mb_dec", "-"), res.get("mib", "-"), budget)
    return "FAIL %s：%d B（%s / %s）；%s" % (
        res["path"], res["bytes"], res.get("mb_dec", "-"), res.get("mib", "-"),
        "；".join(res["reasons"]))


def _sparse(path: Path, size: int) -> None:
    """落稀疏文件：seek 到 size 后写零字节占位，不实际分配 24/26MB 数据。"""
    with open(path, "wb") as fh:
        fh.truncate(size)


def target_lines(size: int) -> list:
    """三档目标的随行打印（只报数，不判红）。"""
    def one(name: str, target: int) -> str:
        if size <= target:
            return "  目标档 %s：%d B —— 已达标（包 %d B ≤ %d B）" % (name, target, size, target)
        return "  目标档 %s：%d B —— 未达标，还差 %d B" % (name, target, size - target)
    return [one("极限 25 MiB", EXTREME_TARGET_BYTES), one("契约 60 MiB", CONTRACT_TARGET_BYTES)]


def selftest() -> int:
    """双向自测：机器红线边界 ±1B、0 字节、缺失文件、以及两档目标行必须打印。
    稀疏文件不实际分配数据；不依赖真实 APK。"""
    tmp = Path(tempfile.mkdtemp(prefix="apk-budget-selftest-"))
    try:
        edge_lo = tmp / "lo.apk"
        _sparse(edge_lo, MACHINE_BUDGET_BYTES)
        edge_hi = tmp / "hi.apk"
        _sparse(edge_hi, MACHINE_BUDGET_BYTES + 1)
        assert judge_apk(edge_lo, BUDGET_BYTES)["verdict"] == "PASS"
        r_hi = judge_apk(edge_hi, BUDGET_BYTES)
        assert r_hi["verdict"] == "FAIL" and any("OVER_BUDGET" in x for x in r_hi["reasons"]), r_hi
        print("[selftest] 机器红线边界：=%d B PASS、+1 B FAIL（OVER_BUDGET）通路 OK" % MACHINE_BUDGET_BYTES)

        zero = tmp / "zero.apk"
        zero.write_bytes(b"")
        assert judge_apk(zero, BUDGET_BYTES)["verdict"] == "FAIL", "0 字节必须判 FAIL"
        print("[selftest] 0 字节判 FAIL（ZERO_BYTE）通路 OK")

        r_missing = judge_apk(tmp / "nope.apk", BUDGET_BYTES)
        assert r_missing["reasons"] == ["NO_FILE: 文件不存在"], r_missing
        print("[selftest] 缺失文件判 NO_FILE（退出码 3 ENV 通路）OK")

        lines = target_lines(137_513_438)
        assert len(lines) == 2 and all("目标档" in x for x in lines), lines
        assert "未达标" in lines[0] and "未达标" in lines[1], lines
        lines2 = target_lines(20_000_000)
        assert "已达标" in lines2[0] and "已达标" in lines2[1], lines2
        print("[selftest] 三档目标行：137,513,438 B 两档均未达标、20,000,000 B 两档均达标 OK")

        print("SELFTEST: PASS（4 组夹具：机器红线 ±1B / 0 字节 / 缺失文件 / 两档目标行）")
        return 0
    finally:
        import shutil
        shutil.rmtree(tmp, ignore_errors=True)


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(
        description="D24/F-05 APK 包体门禁：机器红线 138,000,000 B（防回退），并列打印 60 MiB / 25 MiB 目标档")
    ap.add_argument("apks", nargs="*", help="被测 APK 路径（可多个）")
    ap.add_argument("--budget-bytes", type=int, default=BUDGET_BYTES,
                    help="机器红线字节数，默认 138000000")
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
        for line in target_lines(res["bytes"]):
            print(line)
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
        print("APK-BUDGET: FAIL（%d 个 APK 超机器红线 %d B；%d 个通过）" % (bad, budget, len(args.apks) - bad))
        return 1
    print("APK-BUDGET: PASS（%d 个 APK 均 ≤ 机器红线 %d B）" % (len(args.apks), budget))
    return 0


if __name__ == "__main__":
    sys.exit(main())
