#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""推演 BGM 五段 OGG 纯 python 时长解析（判据 22-7④：合计 <60s，逐段来源可溯）。

直接解析入库 OGG：Vorbis identification header 取采样率，末页 granulePosition 取
总采样数，时长 = 总采样数 / 采样率；只用标准库，不跑 gradle / ffprobe。非 Vorbis /
结构损坏 / 采样率非法 / granule 为负的段标 unparseable、durationSeconds=null，不补
估算秒数，也不计入求和（不按 0 放行）。产出时长回填 BgmAssetLedger.kt，素材重新生成
后必须重跑对账。

输出：stdout JSON（schemaVersion=bgm-ogg-duration-v1）+ 汇总行。
退出码：0 全解析且合计 <60s；1 有未解析段或合计 ≥60s；2 用法 / IO 错误。
用法：python3 data_scripts/parse-bgm-ogg-duration.py [--root <仓根>]
"""
import argparse
import json
import struct
import sys
from pathlib import Path

ROOT_DEFAULT = Path(__file__).resolve().parent.parent
BGM_DIR = Path("app/src/main/assets/bgm")
LIMIT_SECONDS = 60.0
OGGG_PATTERN = b"OggS"
VORBIS_ID = b"vorbis"


def iter_ogg_pages(data: bytes):
    """逐页产出 (granulePosition, bodyOffset, segmentTable)，结构不符即停。"""
    off = 0
    n = len(data)
    while off + 27 <= n:
        if data[off:off + 4] != OGGG_PATTERN:
            break
        segments = data[off + 26]
        seg_table = data[off + 27:off + 27 + segments]
        granule = struct.unpack("<q", data[off + 6:off + 14])[0]
        body_off = off + 27 + segments
        yield granule, body_off, seg_table
        off = body_off + sum(seg_table)


def parse_vorbis_identity(data: bytes):
    """首页首包取 (channels, sampleRate)；非 Vorbis / 头损坏返回 (None, None)。"""
    pages = list(iter_ogg_pages(data))
    if not pages:
        return None, None
    _, body_off, seg_table = pages[0]
    if not seg_table:
        return None, None
    first_packet = data[body_off:body_off + seg_table[0]]
    if len(first_packet) < 16 or first_packet[1:7] != VORBIS_ID:
        return None, None
    channels = first_packet[11]
    sample_rate = struct.unpack("<I", first_packet[12:16])[0]
    if sample_rate <= 0:
        return None, None
    return channels, sample_rate


def parse_file(path: Path) -> dict:
    """解析单个 OGG；任何失败落成 unparseable 条目，不抛异常出函数。"""
    entry = {
        "fileName": path.name,
        "sampleRateHz": None,
        "channels": None,
        "lastGranule": None,
        "durationSeconds": None,
        "status": "unparseable",
        "note": "",
    }
    try:
        data = path.read_bytes()
    except OSError as exc:
        entry["note"] = f"读取失败: {exc}"
        return entry

    channels, sample_rate = parse_vorbis_identity(data)
    if sample_rate is None:
        entry["note"] = "非 Ogg Vorbis 或 identification header 损坏"
        return entry

    granules = [g for g, _, _ in iter_ogg_pages(data)]
    last = next((g for g in reversed(granules) if g >= 0), None)
    if last is None:
        entry["note"] = "末页 granulePosition 缺失或为负"
        return entry

    entry["channels"] = channels
    entry["sampleRateHz"] = sample_rate
    entry["lastGranule"] = last
    entry["durationSeconds"] = round(last / sample_rate, 3)
    entry["status"] = "ok"
    return entry


def main() -> int:
    ap = argparse.ArgumentParser(description="BGM 五段 OGG 纯 python 时长解析")
    ap.add_argument("--root", type=Path, default=ROOT_DEFAULT, help="仓根目录")
    args = ap.parse_args()

    bgm_dir = args.root / BGM_DIR
    if not bgm_dir.is_dir():
        print(f"环境错误：BGM 资产目录不存在: {bgm_dir}", file=sys.stderr)
        return 2

    ogg_files = sorted(bgm_dir.glob("*.ogg"))
    if not ogg_files:
        print("环境错误：BGM 目录下无 .ogg 文件", file=sys.stderr)
        return 2

    entries = [parse_file(f) for f in ogg_files]
    unparsed = [e["fileName"] for e in entries if e["status"] != "ok"]
    total = round(sum(e["durationSeconds"] or 0.0 for e in entries), 3)
    within_limit = not unparsed and total < LIMIT_SECONDS

    report = {
        "schemaVersion": "bgm-ogg-duration-v1",
        "assetDir": str(BGM_DIR),
        "limitSeconds": LIMIT_SECONDS,
        "entries": entries,
        "totalSeconds": total,
        "withinLimit": within_limit,
        "unparsed": unparsed,
    }
    print(json.dumps(report, ensure_ascii=False, indent=2))

    if unparsed:
        print(f"RESULT: 未解析 {len(unparsed)} 段（待核，不计入求和）: {', '.join(unparsed)}")
        return 1
    if not within_limit:
        print(f"RESULT: 五段合计 {total}s ≥ {LIMIT_SECONDS}s 红线")
        return 1
    print(f"RESULT: 五段合计 {total}s < {LIMIT_SECONDS}s，全部解析成功")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
