#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
落文 · 卫星底图金字塔切图脚本（离线可重跑；幂等；不联网）
=========================================================

职责（切片-20:12「8K JPEG，多级金字塔」；切片-19:7-9 LOD0/1/2 共用同一套纹理）：

  1. 只读抓源快照 `data_scripts/_cache/blue-marble-<YYYYMMDD>/` 内原图；
  2. 切四级金字塔 JPEG，落 `app/src/main/assets/map/satellite/`：
       z0.jpg（8K，目标宽 8192）
       z1.jpg（4K，目标宽 4096）
       z2.jpg（2K，目标宽 2048）
       z3.jpg（1K，目标宽 1024）
     缩放算法与 JPEG 质量写死在本脚本（LANCZOS / quality 82），可复跑复现；
  3. 落 `manifest.json`：每级宽高、字节、sha256、源快照名、切图参数；
  4. 原图分辨率不够 8K 时，按实际分辨率生成，manifest 记 `nativeWidth`，
     不许上采样冒充 8K。

边界纪律：
  - 无快照源时构建分支 `sys.exit(2)` 点名缺件；不造占位图、不写空件。
  - `--check`：校验 manifest 与盘上文件一致、sha256 对得上、级数与尺寸递增
    关系正确；不写盘。

退出码：
  0 = 构建/核对成功；1 = 产物校验失败；2 = 源快照缺失（离线未生成，非错误态）。

环境变量：
  SATELLITE_SNAPSHOT  指定快照目录；缺省取 `_cache/blue-marble-<YYYYMMDD>/` 最新一档。
"""

import datetime as _dt
import hashlib
import json
import os
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
CACHE = ROOT / "data_scripts" / "_cache"
OUT_DIR = ROOT / "app" / "src" / "main" / "assets" / "map" / "satellite"
MANIFEST_PATH = OUT_DIR / "manifest.json"

# 四级金字塔：level / 档位名 / 目标宽。宽高比保持原图（全球幅 2:1 等距圆柱投影）。
LAYERS = [
    ("z0", "8K", 8192),
    ("z1", "4K", 4096),
    ("z2", "2K", 2048),
    ("z3", "1K", 1024),
]
JPEG_QUALITY = 82          # 写死：纹理层压缩质量；调整须改本脚本并复跑全量。
RESAMPLING = "LANCZOS"     # 写死：降采样滤波器；与既有金字塔口径一致。
IMAGE_SUFFIXES = {".jpg", ".jpeg", ".png"}

# 超大原图（21600×10800 ≈ 2.33 亿像素）默认会被 PIL 防爆限制拦下；本层是已知
# 公版全球幅，显式放开，避免误报 DecompressionBombError。
Image.MAX_IMAGE_PIXELS = None


def iso_now() -> str:
    return _dt.datetime.now().astimezone().isoformat(timespec="seconds")


def find_snapshot_dir() -> Path | None:
    env = os.environ.get("SATELLITE_SNAPSHOT")
    if env:
        p = Path(env).resolve()
        return p if p.is_dir() else None
    candidates = sorted(CACHE.glob("blue-marble-*"))
    candidates = [p for p in candidates if p.is_dir()]
    return candidates[-1] if candidates else None


def find_source_image(directory: Path) -> Path | None:
    images = [p for p in sorted(directory.iterdir()) if p.suffix.lower() in IMAGE_SUFFIXES]
    return images[0] if images else None


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def fail_source(reason: str) -> "None":
    print(f"[build-satellite-pyramid] 源快照缺失：{reason}", file=sys.stderr)
    sys.exit(2)


def build() -> int:
    snap_dir = find_snapshot_dir()
    if snap_dir is None:
        fail_source("`_cache/blue-marble-<YYYYMMDD>/` 不存在；先跑 fetch-satellite.py 抓源")
    source = find_source_image(snap_dir)
    if source is None:
        fail_source(f"快照目录内无原图：{snap_dir}")

    with Image.open(source) as im:
        native_w, native_h = im.size
        source_sha = sha256_file(source)
        source_bytes = source.stat().st_size

        OUT_DIR.mkdir(parents=True, exist_ok=True)
        layers_meta = []
        for level, band, target_w in LAYERS:
            # 规则：原图宽 ≤ 目标宽时按实际分辨率落盘，不放大；manifest 记 upscaled=false。
            if native_w <= target_w:
                out_w, out_h, upscaled = native_w, native_h, False
                work = im.copy()
            else:
                out_w = target_w
                out_h = round(target_w * native_h / native_w)
                upscaled = False
                work = im.resize((out_w, out_h), Image.Resampling.LANCZOS)
            out_path = OUT_DIR / f"{level}.jpg"
            work.convert("RGB").save(
                out_path, format="JPEG", quality=JPEG_QUALITY, optimize=True
            )
            layers_meta.append({
                "level": level,
                "band": band,
                "targetWidth": target_w,
                "width": out_w,
                "height": out_h,
                "bytes": out_path.stat().st_size,
                "sha256": sha256_file(out_path),
                "upscaled": upscaled,
            })

    manifest = {
        "generator": "data_scripts/build-satellite-pyramid.py",
        "generatedAtISO": iso_now(),
        "source": {
            "snapshotDir": snap_dir.name,
            "sourceFile": source.name,
            "nativeWidth": native_w,
            "nativeHeight": native_h,
            "bytes": source_bytes,
            "sha256": source_sha,
        },
        "params": {
            "format": "JPEG",
            "jpegQuality": JPEG_QUALITY,
            "resampling": RESAMPLING,
        },
        "layers": layers_meta,
    }
    MANIFEST_PATH.write_text(
        json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    print(f"[build-satellite-pyramid] 金字塔落档完成：{OUT_DIR}（{len(layers_meta)} 级）")
    return 0


def _check(manifest: dict) -> list[str]:
    problems: list[str] = []
    layers = manifest.get("layers", [])
    if [l["level"] for l in layers] != [lv for lv, _, _ in LAYERS]:
        problems.append(f"层级序列不符：{[l['level'] for l in layers]}")

    prev = None
    for layer in layers:
        level = layer["level"]
        path = OUT_DIR / f"{level}.jpg"
        if not path.is_file():
            problems.append(f"{level}.jpg 不在盘上")
            continue
        if path.stat().st_size != layer["bytes"]:
            problems.append(f"{level}.jpg 字节数与 manifest 不符")
        if sha256_file(path) != layer["sha256"]:
            problems.append(f"{level}.jpg sha256 与 manifest 不符")
        with Image.open(path) as im:
            w, h = im.size
        if (w, h) != (layer["width"], layer["height"]):
            problems.append(f"{level}.jpg 实际尺寸 {w}×{h} 与 manifest {layer['width']}×{layer['height']} 不符")
        if layer["upscaled"]:
            problems.append(f"{level} 被标记为上采样，违反「不上采样冒充高档」纪律")
        if prev is not None:
            # 尺寸严格递减：高一级（z0）必须宽于高于低一级。
            if not (w < prev[0] and h < prev[1]):
                problems.append(f"{level} 尺寸未小于上一级 {prev[2]}")
        prev = (w, h, level)

    source = manifest.get("source", {})
    native_w = source.get("nativeWidth")
    if native_w:
        for layer in layers:
            if layer["width"] > native_w:
                problems.append(f"{layer['level']} 宽 {layer['width']} 超过原图 nativeWidth {native_w}")

    # 全球幅等距圆柱投影宽高比应约 2:1，允许 2% 容差（缩放下取整误差）。
    for layer in layers:
        ratio = layer["width"] / layer["height"]
        if abs(ratio - 2.0) > 0.02:
            problems.append(f"{layer['level']} 宽高比 {ratio:.3f} 偏离 2:1")
    return problems


def check() -> int:
    snap_dir = find_snapshot_dir()
    if snap_dir is None or find_source_image(snap_dir) is None:
        fail_source("`_cache/blue-marble-<YYYYMMDD>/` 内无原图；金字塔产物无从核对")
    if not MANIFEST_PATH.is_file():
        fail_source(f"manifest.json 不存在：{MANIFEST_PATH}（未构建过金字塔）")
    manifest = json.loads(MANIFEST_PATH.read_text(encoding="utf-8"))
    problems = _check(manifest)
    if problems:
        for p in problems:
            print(f"[check] 失败：{p}", file=sys.stderr)
        return 1
    for layer in manifest["layers"]:
        print(f"[check] {layer['level']}.jpg {layer['width']}×{layer['height']} "
              f"{layer['bytes']} B sha256 {layer['sha256'][:12]}… OK")
    print("[check] manifest 与盘上文件、sha256、尺寸递增关系全部一致")
    return 0


def main() -> int:
    if "--check" in sys.argv[1:]:
        return check()
    return build()


if __name__ == "__main__":
    try:
        sys.exit(main())
    except SystemExit:
        raise
    except Exception as exc:
        print(f"[build-satellite-pyramid] 意外错误：{type(exc).__name__}: {exc}", file=sys.stderr)
        sys.exit(1)
