#!/usr/bin/env python3
"""切片-17 地表覆盖层：生成 512×512 土地覆盖 PNG（七类 + 极地冰盖）。

为什么需要这道德：切片-17 要求「在高程图之外再加一张同分辨率土地覆盖 PNG，每像素颜色代表一种
地表类型」；审计 17-4（C 真缺）核实此前 assets 内没有覆盖图，分类全部走程序化 fbm 波段。本脚本
把程序化分布固化成一张可入库的 PNG，供 Android 端 BitmapFactory 解码后按最近邻归类。

覆盖颜色与 `ui/map/globe/terrain/CoverType.kt` 逐值对应（hex / r / g / b）：
    森林 #2D5A27  草地 #7A9A3A  裸土 #A08060  沙漠 #D4B896
    雪线 #F0F0EE  水域 #3C6E8A  城市 #8A7A6A  冰盖 #DCE8EE
雪线按规格由高程 >3500m 自动算，不读覆盖图；PNG 内不单独画雪线像素。

实现说明（不依赖 PIL / numpy，纯标准库 zlib + struct 手写 PNG 编码，便于离线复跑）：
- 确定性值噪声 + fBm，种子与 `FbmNoise(seed=20261123)` 一致，兜底程序化分布与覆盖图轮廓对齐；
- 海陆掩膜 / 波段阈值与 `TerrainSource.coverType` 同口径（landMask >0.52，band 0.66 / 0.50 / 0.36）；
- 城市格：8×8 像元簇内 hash 高阈值稀疏成块，呼应城池光柱；
- PNG：8bit RGB，扫描线 filter=0，zlib 默认压缩；IDAT 单块写入。

复跑：
    python3 docs/tools/gen_landcover_png.py
默认写回仓库内 `app/src/main/assets/map/terrain/landcover_512.png`；
也可 `--out <路径>` 指定输出。退出码：0 成功；2 参数 / IO 错误。
"""

from __future__ import annotations

import argparse
import os
import struct
import zlib

SIZE = 512
SEED = 20261123

# ── 覆盖类型基准色（与 CoverType.kt 同步，勿改单侧）─────────────────────────────
COLORS = {
    "FOREST": (0x2D, 0x5A, 0x27),
    "GRASS": (0x7A, 0x9A, 0x3A),
    "SOIL": (0xA0, 0x80, 0x60),
    "DESERT": (0xD4, 0xB8, 0x96),
    "SNOW": (0xF0, 0xF0, 0xEE),
    "WATER": (0x3C, 0x6E, 0x8A),
    "URBAN": (0x8A, 0x7A, 0x6A),
    "ICE": (0xDC, 0xE8, 0xEE),
}

POLAR_LAT_DEG = 66.5
OCEAN_MASK = 0.52
BAND_FOREST = 0.66
BAND_GRASS = 0.50
BAND_SOIL = 0.36


def _hash(ix: int, iz: int) -> float:
    """整数哈希 → [0,1)，与 FbmNoise.hash 同公式（确定性，无随机态）。"""
    h = ix * 374761393 + iz * 668265263 + SEED * 2246822519
    h = h ^ (h >> 13)
    h = (h * 1274126177) & 0xFFFFFFFF
    h = h ^ (h >> 16)
    return (h & 0x7FFFFFFF) / 0x7FFFFFFF


def _smooth(t: float) -> float:
    return t * t * (3.0 - 2.0 * t)


def value_noise(x: float, z: float) -> float:
    ix = int(x // 1)
    iz = int(z // 1)
    fx = x - ix
    fz = z - iz
    a = _hash(ix, iz)
    b = _hash(ix + 1, iz)
    c = _hash(ix, iz + 1)
    d = _hash(ix + 1, iz + 1)
    ux = _smooth(fx)
    uz = _smooth(fz)
    return a + (b - a) * ux + ((c + (d - c) * ux) - (a + (b - a) * ux)) * uz


def fbm(x: float, z: float, octaves: int = 4) -> float:
    amp = 1.0
    freq = 1.0
    total = 0.0
    norm = 0.0
    for _ in range(octaves):
        total += amp * value_noise(x * freq, z * freq)
        norm += amp
        amp *= 0.5
        freq *= 2.0
    return total / norm


def biome_at(px: int, py: int) -> str:
    """像元坐标 → 覆盖类型键；经纬反算口径与 LandCoverSampler 映射一致。"""
    lat = 90.0 - (py + 0.5) / SIZE * 180.0
    lng = (px + 0.5) / SIZE * 360.0 - 180.0
    u = (lng + 180.0) / 360.0
    v = (90.0 - lat) / 180.0

    if abs(lat) > POLAR_LAT_DEG:
        return "ICE"
    if fbm(u * 4.0, v * 2.0, 5) <= OCEAN_MASK:
        return "WATER"

    band = fbm(u * 8.0, v * 4.0, 4)
    if band > BAND_FOREST:
        cover = "FOREST"
    elif band > BAND_GRASS:
        cover = "GRASS"
    elif band > BAND_SOIL:
        cover = "SOIL"
    else:
        cover = "DESERT"

    # 城市：8×8 簇内 hash 高阈值稀疏成块（仅落在草地 / 裸土格，不盖森林水体）。
    if cover in ("GRASS", "SOIL") and _hash(px // 8, py // 8) > 0.93:
        return "URBAN"
    return cover


def _png_chunk(tag: bytes, data: bytes) -> bytes:
    return (
        struct.pack(">I", len(data))
        + tag
        + data
        + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)
    )


def encode_png(pixels: list[tuple[int, int, int]]) -> bytes:
    """pixels 为 SIZE*SIZE 个 RGB 元组；返回完整 PNG 字节。"""
    raw = bytearray()
    for row in range(SIZE):
        raw.append(0)  # filter: none
        for col in range(SIZE):
            r, g, b = pixels[row * SIZE + col]
            raw += bytes((r, g, b))

    ihdr = struct.pack(">IIBBBBB", SIZE, SIZE, 8, 2, 0, 0, 0)
    png = b"\x89PNG\r\n\x1a\n"
    png += _png_chunk(b"IHDR", ihdr)
    png += _png_chunk(b"IDAT", zlib.compress(bytes(raw), 9))
    png += _png_chunk(b"IEND", b"")
    return png


def main() -> int:
    parser = argparse.ArgumentParser(description="生成 512×512 土地覆盖 PNG")
    here = os.path.dirname(os.path.abspath(__file__))
    default_out = os.path.normpath(
        os.path.join(here, "..", "..", "app", "src", "main", "assets", "map", "terrain", "landcover_512.png")
    )
    parser.add_argument("--out", default=default_out, help="输出 PNG 路径")
    args = parser.parse_args()

    pixels: list[tuple[int, int, int]] = []
    counts: dict[str, int] = {}
    for py in range(SIZE):
        for px in range(SIZE):
            key = biome_at(px, py)
            counts[key] = counts.get(key, 0) + 1
            pixels.append(COLORS[key])

    out_dir = os.path.dirname(args.out)
    os.makedirs(out_dir, exist_ok=True)
    with open(args.out, "wb") as fh:
        fh.write(encode_png(pixels))

    size = os.path.getsize(args.out)
    print(f"wrote {args.out} ({size} bytes)")
    for key, count in sorted(counts.items()):
        print(f"  {key}: {count} px")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
