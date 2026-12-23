#!/usr/bin/env python3
"""
verify_apk.py — 出包链静态校验：结构 / 签名存在性 / 资源 / dex / 摘要。

为什么存在：
  出包前对回捞的 APK 做不依赖 Android SDK 的静态把关：结构能解开、签名位存在、
  资源与 dex 齐活，并给出交付要贴的 SHA-256 与字节大小。每项单独打印 PASS/FAIL
  与依据，不许只打印总数。

限制（务必先读）：
  本脚本只做「签名文件存在性 + zip 完整性」检查，**不做 JAR/APK 签名的密码学验签**：
  验签需要 apksigner 或第三方密码学库，按本仓约束（只用标准库、不引第三方依赖）
  不在范围内。存在性 PASS 不等于签名有效；若交付前需要验签，另走 apksigner 链路。

用法：
  python3 docs/tools/verify_apk.py <apk-path>

退出码：
  0  五项全部 PASS。
  1  任一校验 FAIL（逐项打印 PASS/FAIL 与依据）。
  2  环境错误：文件不存在 / 不可读 / 不是合法 zip。
"""

import argparse
import hashlib
import re
import sys
import zipfile
from pathlib import Path

MIN_SIZE = 1 * 1024 * 1024  # 1 MiB：debug APK 低于此值基本是残包
CERT_SUFFIX = (".rsa", ".dsa", ".ec")
DEX_RE = re.compile(r"classes\d*\.dex")


def _fmt_size(n):
    return "%d 字节（%.2f MiB）" % (n, n / 1024 / 1024)


def main(argv=None):
    ap = argparse.ArgumentParser(description="APK 出包静态校验")
    ap.add_argument("apk", help="待校验 APK 路径")
    args = ap.parse_args(argv)

    p = Path(args.apk)
    results = []  # (序号, 标题, 是否 PASS, 依据/原因)

    # 可读性前置检查：文件不在 / 读不出，直接退出码 2。
    if not p.is_file():
        print("✗ 文件不存在或不可读：%s" % p, file=sys.stderr)
        return 2
    try:
        raw = p.read_bytes()
    except OSError as e:
        print("✗ 文件读取失败：%s" % e, file=sys.stderr)
        return 2

    try:
        zf = zipfile.ZipFile(p)
    except (zipfile.BadZipFile, OSError) as e:
        print("✗ 不是合法 zip（APK 本质是 zip）：%s" % e, file=sys.stderr)
        return 2

    names = zf.namelist()
    infos = {i.filename: i for i in zf.infolist()}

    # 1. 结构与体积：存在、>1 MiB、zip 完整、必备条目齐活。
    size = len(raw)
    bad = zf.testzip()
    manifest = "AndroidManifest.xml" in names
    dex_entries = [n for n in names if DEX_RE.fullmatch(n)]
    arsc = "resources.arsc" in names
    c1_ok = size > MIN_SIZE and bad is None and manifest and dex_entries and arsc
    c1_why = "大小 %s；zip 完整性=%s；AndroidManifest.xml=%s；resources.arsc=%s；dex=%d 个" % (
        _fmt_size(size),
        "完整" if bad is None else "损坏于 %s" % bad,
        "在" if manifest else "缺",
        "在" if arsc else "缺",
        len(dex_entries),
    )
    if not c1_ok:
        missing = []
        if size <= MIN_SIZE:
            missing.append("体积 ≤ 1 MiB")
        if bad is not None:
            missing.append("zip 损坏（%s）" % bad)
        if not manifest:
            missing.append("缺 AndroidManifest.xml")
        if not dex_entries:
            missing.append("缺 classes*.dex")
        if not arsc:
            missing.append("缺 resources.arsc")
        c1_why += "；未过项：" + "、".join(missing)
    results.append((1, "结构与体积", c1_ok, c1_why))

    # 2. 签名存在性：META-INF 下 MANIFEST.MF + 证书块（.RSA/.DSA/.EC）。
    #    仅存在性与 zip 完整性，不做密码学验签（见模块 docstring 限制）。
    meta = [n for n in names if n.upper().startswith("META-INF/")]
    mf = any(n.upper() == "META-INF/MANIFEST.MF" for n in names)
    certs = [n for n in meta if n.lower().endswith(CERT_SUFFIX)]
    c2_ok = bool(mf and certs)
    c2_why = "MANIFEST.MF=%s；证书块=%s；仅存在性校验，未做密码学验签" % (
        "在" if mf else "缺",
        ", ".join(Path(c).name for c in certs) if certs else "缺",
    )
    results.append((2, "签名存在性", c2_ok, c2_why))

    # 3. 资源：resources.arsc 非空；res/ 下条目数为正。
    arsc_info = infos.get("resources.arsc")
    arsc_nonempty = arsc_info is not None and arsc_info.file_size > 0
    res_entries = [n for n in names if n.startswith("res/") and not n.endswith("/")]
    c3_ok = arsc_nonempty and len(res_entries) > 0
    c3_why = "resources.arsc=%s；res/ 条目=%d" % (
        "%d 字节" % arsc_info.file_size if arsc_nonempty else "缺或为空",
        len(res_entries),
    )
    results.append((3, "资源齐活", c3_ok, c3_why))

    # 4. dex：数量 ≥1 且每个 dex 解压后大小 > 0。
    dex_zero = [n for n in dex_entries if infos[n].file_size == 0]
    c4_ok = len(dex_entries) >= 1 and not dex_zero
    c4_why = "dex=%d 个；空 dex=%s" % (
        len(dex_entries),
        ", ".join(dex_zero) if dex_zero else "无",
    )
    results.append((4, "dex 齐活", c4_ok, c4_why))

    # 5. 摘要：SHA-256 + 字节大小（交付时要贴）；可读即 PASS。
    sha256 = hashlib.sha256(raw).hexdigest()
    results.append((5, "SHA-256 与体积", True, "SHA-256=%s；大小=%s" % (sha256, _fmt_size(size))))

    # 逐项打印，PASS/FAIL 与依据同行。
    failed = 0
    for idx, title, ok, why in results:
        mark = "PASS" if ok else "FAIL"
        if not ok:
            failed += 1
        print("[%s] %d. %s — %s" % (mark, idx, title, why))

    print("RESULT: %s (%d/5)" % ("PASS" if failed == 0 else "FAIL", 5 - failed))
    if failed:
        print("✗ 存在 FAIL 项，该 APK 不许交付；按上方依据处理后重取包重验。", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
