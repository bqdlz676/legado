#!/usr/bin/env python3
"""APK 16 KiB 页对齐检查（自研实现，思路来自 Android 15+ 的 16KB page 要求）。

为什么需要这道德：Android 15 起有设备使用 16 KiB 内存页，Google Play 对面向 Android 15+ 的应用
要求 64 位 ABI 的每个 .so 满足两条——ELF 的每个 PT_LOAD 段 p_align ≥ 16384，
以及以 STORED（不压缩）方式放进 APK 的 .so 其数据起点按 16384 对齐；压缩存放的 .so 安装时解压，不受第二条约束。
落文用 Cronet（AAR 自带 .so），这类装机即崩的问题静态检查比等真机快得多，因此纳入出包校验。

实现说明（不复制任何第三方代码，只按公开规范自写）：
- 直接读 ZIP 中央目录拿 compress_type / header_offset；
- 用本地文件头里的文件名长度与 extra 长度算出数据起点；
- ELF 头按 64/32 位与两种字节序解析 e_phoff/e_phentsize/e_phnum，逐个程序头取 PT_LOAD 的 p_align。

用法：
    python3 docs/tools/apk_16k_check.py <apk> [--strict]
退出码：0 通过（或仅 32 位不满足时仍通过）；1 有 64 位 ABI 不满足（--strict 时生效）；2 参数/IO 错误。
"""

from __future__ import annotations

import argparse
import struct
import sys
import zipfile

PAGE_16K = 16384
ABI64 = ("arm64-v8a", "x86_64")
PT_LOAD = 1
LOCAL_HEADER_FIXED = 30


def elf_pt_load_aligns(data: bytes) -> list[int]:
    if len(data) < 52 or data[:4] != b"\x7fELF":
        raise ValueError("不是 ELF")
    elf_class = data[4]
    endian = data[5]
    if endian not in (1, 2):
        raise ValueError("未知字节序")
    order = "<" if endian == 1 else ">"
    if elf_class == 2:
        phoff = struct.unpack_from(order + "Q", data, 0x20)[0]
        phentsize, phnum = struct.unpack_from(order + "HH", data, 0x36)
        type_off, align_off, align_fmt = 0, 0x30, order + "Q"
    elif elf_class == 1:
        phoff = struct.unpack_from(order + "I", data, 0x1C)[0]
        phentsize, phnum = struct.unpack_from(order + "HH", data, 0x2A)
        type_off, align_off, align_fmt = 0, 0x1C, order + "I"
    else:
        raise ValueError("未知 ELF class")
    out = []
    for i in range(phnum):
        base = phoff + i * phentsize
        if base + phentsize > len(data):
            raise ValueError("程序头越界")
        if struct.unpack_from(order + "I", data, base + type_off)[0] == PT_LOAD:
            out.append(struct.unpack_from(align_fmt, data, base + align_off)[0])
    return out


def entry_data_offset(zf: zipfile.ZipFile, info: zipfile.ZipInfo) -> int:
    """从本地文件头算出该条目的数据起点（中央目录里的 header_offset 指向本地头的起始）。"""
    with open(zf.filename, "rb") as fh:
        fh.seek(info.header_offset)
        head = fh.read(LOCAL_HEADER_FIXED)
    name_len, extra_len = struct.unpack_from("<HH", head, 26)
    return info.header_offset + LOCAL_HEADER_FIXED + name_len + extra_len


def check(apk: str) -> tuple[list[str], list[str]]:
    """返回 (问题列表, 信息列表)。问题只对 64 位 ABI 记。"""
    problems: list[str] = []
    notes: list[str] = []
    with zipfile.ZipFile(apk) as zf:
        zf.filename = apk  # entry_data_offset 需要路径
        sos = [i for i in zf.infolist() if i.filename.startswith("lib/") and i.filename.endswith(".so")]
        if not sos:
            notes.append("APK 内没有 lib/**/*.so，本项不适用（纯 JVM 应用可视为通过）")
            return problems, notes
        for info in sos:
            # lib/<abi>/<name>.so 只有两段分隔，不能按 >=3 判断（曾经误判成 32 位而漏报）。
            parts = info.filename.split("/")
            abi = parts[1] if len(parts) >= 3 else "?"
            is64 = abi in ABI64
            try:
                aligns = elf_pt_load_aligns(zf.read(info))
            except ValueError as exc:
                (problems if is64 else notes).append(f"{info.filename}: ELF 解析失败（{exc}）")
                continue
            bad_elf = [a for a in aligns if a < PAGE_16K]
            if bad_elf and is64:
                problems.append(f"{info.filename}: PT_LOAD p_align 低于 16384（{sorted(set(bad_elf))}）")
            elif bad_elf:
                notes.append(f"{info.filename}: 32 位 ABI，p_align 低于 16384 不判失败（{sorted(set(bad_elf))}）")
            if info.compress_type == zipfile.ZIP_STORED and is64:
                off = entry_data_offset(zf, info)
                if off % PAGE_16K:
                    problems.append(
                        f"{info.filename}: STORED 存放但数据起点 {off} 未按 16384 对齐（余 {off % PAGE_16K}）")
    return problems, notes


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("apk")
    ap.add_argument("--strict", action="store_true", help="有问题即退 1（默认也退 1，此参数保留给 CI 显式声明）")
    args = ap.parse_args()
    try:
        problems, notes = check(args.apk)
    except (OSError, zipfile.BadZipFile) as exc:
        print(f"apk_16k_check: 读取失败：{exc}", file=sys.stderr)
        return 2
    for n in notes:
        print(f"apk_16k_check: NOTE {n}")
    if problems:
        for p in problems:
            print(f"apk_16k_check: FAIL {p}", file=sys.stderr)
        print("apk_16k_check: 判红", file=sys.stderr)
        return 1
    print("apk_16k_check: OK")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
