#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 河工专书锚本取件（20261202）。

为什么是这段
  黄河汉唐清三版顶点回源需要河工专书作锚：河防通议（宋金河防制度汇编，
  元沙克什重订）、行水金鉴（历代河事编年）、直隶河渠志（畿辅河渠）、
  禹贡锥指（上游积石/龙门等河源考证，含略例）。治河方略、续行水金鉴
  不在殆知阁树内，本单不取，报告中写实。

口径
  - 从殆知阁 sparse 克隆 git 对象树逐字取 blob（``git cat-file blob HEAD:<路径>``），
    落盘到 ``data_scripts/_cache/hegong-20261202/``；本单不进 ``books/``、不写 catalog。
  - 每部落盘记字节、行数、sha256，写同目录 ``MANIFEST.tsv``；断网重建只读本目录。
  - 纯标准库；幂等（无时间戳、无随机序）；不联网、不本地编译、不写 git。

用法（仓库根）
  python3 data_scripts/fetch-hegong-anchors-20261202.py
"""
from __future__ import annotations

import hashlib
import os
import subprocess

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CACHE_GIT = os.path.join(REPO_ROOT, "data_scripts", "_cache", "dz-sparse")
OUT_DIR = os.path.join(REPO_ROOT, "data_scripts", "_cache", "hegong-20261202")
MANIFEST = "MANIFEST.tsv"

# 本单取用的四部河工书（禹贡锥指略例附入作体例参照）。
# 键 = 落盘文件名；值 = dz-sparse 内 blob 路径。
SOURCES: dict[str, str] = {
    "河防通议.txt": "史藏/地理/河防通议.txt",
    "行水金鉴.txt": "史藏/地理/行水金鉴.txt",
    "直隶河渠志.txt": "史藏/地理/直隶河渠志.txt",
    "禹贡锥指.txt": "儒藏/尚书/禹贡锥指.txt",
    "禹贡锥指略例.txt": "儒藏/尚书/禹贡锥指略例.txt",
}

MANIFEST_HEADER = ["book", "blob", "bytes", "lines", "sha256"]


def git(*args: str) -> bytes:
    p = subprocess.run(["git", "-C", CACHE_GIT, *args],
                        capture_output=True, check=True)
    return p.stdout


def main() -> int:
    os.makedirs(OUT_DIR, exist_ok=True)
    rows: list[list[str]] = []
    for book, blob in SOURCES.items():
        raw = git("cat-file", "blob", "HEAD:" + blob)
        text = raw.decode("utf-8")
        lines = len(text.splitlines())
        digest = hashlib.sha256(raw).hexdigest()
        with open(os.path.join(OUT_DIR, book), "wb") as f:
            f.write(raw)
        rows.append([book, blob, str(len(raw)), str(lines), digest])
        print(f"  {book}: {len(raw)} B / {lines} 行 / sha256={digest[:12]}…")

    header = "\t".join(MANIFEST_HEADER)
    body = ["\t".join(r) for r in rows]
    with open(os.path.join(OUT_DIR, MANIFEST), "w", encoding="utf-8",
              newline="\n") as f:
        f.write(header + "\n" + "\n".join(body) + "\n")
    print(f"  写入 {MANIFEST}（{len(rows)} 部）")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
