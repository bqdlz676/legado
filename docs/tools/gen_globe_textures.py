#!/usr/bin/env python3
"""切片-19 / 审计 19-7、19-8：生成地球仪三张 2K 本地缓存纹理（白天 / 夜景 / 云层）。

为什么需要这道德：
- 19-8 规格要求「Blue Marble 2K 缓存本地，首次打开 ≤800ms」，此前 assets 内无实拍 /
  程序化固化底图，三档纹理全走 PROCEDURAL fallback；
- 19-7 规格要求暗半球叠加 NASA Black Marble 夜景，此前夜景为程序化金点兜底，未捆绑贴图。

本脚本把确定性 fbm / 值噪声分布固化成三张可入库 PNG，供 Android 端解码后按经纬采样：
  - day_blue_marble_2k.png    2048×1024 RGB：海陆 + 极地冰盖 + 浅海过渡；
  - night_black_marble_2k.png 2048×1024 RGB：深黑底 + 陆地暖金城市群聚；
  - clouds_2k.png             2048×1024 灰度：云密度掩膜（白=厚云，黑=晴空）。

实现说明（与 gen_landcover_png.py 同口径，纯标准库 zlib + struct 手写 PNG 编码）：
- 确定性整数哈希 + 值噪声 + fBm，种子固定，复跑字节一致；不依赖 PIL / numpy / 随机态；
- 噪声先在 256×128 粗网格求值再双线性上采样，压低高频颗粒，保证单张压缩后 <1.5MB；
- 颜色口径与切片-19 / 覆盖图调色板对齐：海洋底 #1B3A5C、浅海 #3A7A8A、冰盖 #DCE8EE；
- 云层用灰度图（color type 0）：亮度即云密度，既有纯 JVM 解码器可直读，alpha 由渲染层派生。

复跑：
    python3 docs/tools/gen_globe_textures.py
默认写回仓库内 `app/src/main/assets/map/globe/`；也可 `--out-dir <目录>` 指定。
退出码：0 成功；2 参数 / IO 错误。
"""

from __future__ import annotations

import argparse
import os
import struct
import zlib

WIDTH = 2048
HEIGHT = 1024
SEED = 20261217

# 粗噪声网格（上采样到 2048×1024）；低频大区利于 zlib 压缩，单张压在 1.5MB 内。
COARSE_U = 256
COARSE_V = 128

POLAR_LAT_DEG = 66.5
OCEAN_MASK = 0.52
BAND_FOREST = 0.66
BAND_GRASS = 0.50
BAND_SOIL = 0.36

# ── 调色板（与切片-19 海洋段 / CoverType.kt 覆盖色同步，勿改单侧）─────────────────
OCEAN_DEEP = (0x1B, 0x3A, 0x5C)
OCEAN_SHALLOW = (0x3A, 0x7A, 0x8A)
ICE = (0xDC, 0xE8, 0xEE)
FOREST = (0x2D, 0x5A, 0x27)
GRASS = (0x7A, 0x9A, 0x3A)
SOIL = (0xA0, 0x80, 0x60)
DESERT = (0xD4, 0xB8, 0x96)
NIGHT_BG = (0x05, 0x07, 0x0D)
CITY_GOLD = (0xF0, 0xC0, 0x60)

BUDGET_BYTES = 1_500_000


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


def _bilinear(grid: list[list[float]], u: float, v: float) -> float:
    """粗网格双线性插值；u/v ∈ [0,1]。"""
    cu = u * (COARSE_U - 1)
    cv = v * (COARSE_V - 1)
    x0 = int(cu)
    y0 = int(cv)
    x1 = min(x0 + 1, COARSE_U - 1)
    y1 = min(y0 + 1, COARSE_V - 1)
    fx = cu - x0
    fy = cv - y0
    a = grid[y0][x0]
    b = grid[y0][x1]
    c = grid[y1][x0]
    d = grid[y1][x1]
    top = a + (b - a) * fx
    bot = c + (d - c) * fx
    return top + (bot - top) * fy


def _build_grid(scale_u: float, scale_v: float, octaves: int) -> list[list[float]]:
    grid: list[list[float]] = []
    for j in range(COARSE_V):
        v = j / (COARSE_V - 1)
        row: list[float] = []
        for i in range(COARSE_U):
            u = i / (COARSE_U - 1)
            row.append(fbm(u * scale_u, v * scale_v, octaves))
        grid.append(row)
    return grid


def _mix(a: tuple[int, int, int], b: tuple[int, int, int], t: float) -> tuple[int, int, int]:
    return tuple(round(a[k] + (b[k] - a[k]) * t) for k in range(3))  # type: ignore[return-value]


def day_pixel(grid_land: list[list[float]], grid_band: list[list[float]],
              u: float, v: float, lat: float) -> tuple[int, int, int]:
    if abs(lat) > POLAR_LAT_DEG:
        return ICE
    land = _bilinear(grid_land, u, v)
    if land <= OCEAN_MASK:
        # 浅海：粗网格相邻陆地近邻则过渡到 turquoise（切片-19：离陆地 3 像素内变浅海）。
        near = False
        for du in (-1, 0, 1):
            for dv in (-1, 0, 1):
                nu = min(max(u + du / COARSE_U, 0.0), 1.0)
                nv = min(max(v + dv / COARSE_V, 0.0), 1.0)
                if _bilinear(grid_land, nu, nv) > OCEAN_MASK:
                    near = True
        return OCEAN_SHALLOW if near else OCEAN_DEEP
    band = _bilinear(grid_band, u, v)
    if band > BAND_FOREST:
        cover = FOREST
    elif band > BAND_GRASS:
        cover = GRASS
    elif band > BAND_SOIL:
        cover = SOIL
    else:
        cover = DESERT
    # 高纬陆地微压冷白，呼应极地冰盖过渡。
    polar_t = max(0.0, (abs(lat) - 55.0) / (POLAR_LAT_DEG - 55.0))
    return _mix(cover, ICE, polar_t * 0.5)


def night_pixel(grid_land: list[list[float]], u: float, v: float,
                cell_x: int, cell_y: int) -> tuple[int, int, int]:
    land = _bilinear(grid_land, u, v)
    if land <= OCEAN_MASK:
        return NIGHT_BG
    # 城市群聚：粗 8×8 胞格内哈希高阈值点亮；胞格内再按位置衰减成簇，像无数金点。
    if _hash(cell_x, cell_y) <= 0.90:
        return NIGHT_BG
    local = _hash(cell_x * 7 + int(u * 8), cell_y * 7 + int(v * 8))
    if local <= 0.55:
        return NIGHT_BG
    t = min(1.0, (local - 0.55) / 0.45)
    return _mix(NIGHT_BG, CITY_GOLD, 0.35 + 0.65 * t)


def cloud_pixel(grid: list[list[float]], u: float, v: float) -> int:
    density = _bilinear(grid, u, v)
    # fbm 均值约 0.5、波动区间窄；阈值压到 0.38、斜率 2.6，让云带成块出现而非全黑。
    gray = (density - 0.38) * 2.6
    return round(min(1.0, max(0.0, gray)) * 255)


def _png_chunk(tag: bytes, data: bytes) -> bytes:
    return (
        struct.pack(">I", len(data))
        + tag
        + data
        + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)
    )


def encode_png(width: int, height: int, channels: int, rows: list[bytes]) -> bytes:
    """rows 为每行像素字节（不含 filter 前缀）；channels=3 RGB，=1 灰度。"""
    color_type = 2 if channels == 3 else 0
    raw = bytearray()
    for row in rows:
        raw.append(0)  # filter: none
        raw += row
    ihdr = struct.pack(">IIBBBBB", width, height, 8, color_type, 0, 0, 0)
    png = b"\x89PNG\r\n\x1a\n"
    png += _png_chunk(b"IHDR", ihdr)
    png += _png_chunk(b"IDAT", zlib.compress(bytes(raw), 9))
    png += _png_chunk(b"IEND", b"")
    return png


def _row_pixels(width: int, channels: int, px: list[int]) -> list[bytes]:
    rows: list[bytes] = []
    for y in range(HEIGHT):
        start = y * width * channels
        rows.append(bytes(px[start:start + width * channels]))
    return rows


def main() -> int:
    parser = argparse.ArgumentParser(description="生成地球仪三张 2K 缓存纹理 PNG")
    here = os.path.dirname(os.path.abspath(__file__))
    default_out = os.path.normpath(
        os.path.join(here, "..", "..", "app", "src", "main", "assets", "map", "globe")
    )
    parser.add_argument("--out-dir", default=default_out, help="输出目录")
    args = parser.parse_args()

    os.makedirs(args.out_dir, exist_ok=True)

    # 两张底图共用海陆掩膜；波段 / 云层各自一张 fbm 网格。
    grid_land = _build_grid(4.0, 2.0, 5)
    grid_band = _build_grid(8.0, 4.0, 4)
    grid_cloud = _build_grid(3.0, 2.0, 4)

    day_px: list[int] = []
    night_px: list[int] = []
    cloud_px: list[int] = []
    for py in range(HEIGHT):
        v = py / (HEIGHT - 1)
        lat = 90.0 - v * 180.0
        for px in range(WIDTH):
            u = px / (WIDTH - 1)
            r, g, b = day_pixel(grid_land, grid_band, u, v, lat)
            day_px += [r, g, b]
            nr, ng, nb = night_pixel(grid_land, u, v, px // 8, py // 8)
            night_px += [nr, ng, nb]
            cloud_px.append(cloud_pixel(grid_cloud, u, v))

    outputs = {
        "day_blue_marble_2k.png": encode_png(WIDTH, HEIGHT, 3, _row_pixels(WIDTH, 3, day_px)),
        "night_black_marble_2k.png": encode_png(WIDTH, HEIGHT, 3, _row_pixels(WIDTH, 3, night_px)),
        "clouds_2k.png": encode_png(WIDTH, HEIGHT, 1, _row_pixels(WIDTH, 1, cloud_px)),
    }

    for name, blob in outputs.items():
        out_path = os.path.join(args.out_dir, name)
        with open(out_path, "wb") as fh:
            fh.write(blob)
        size = os.path.getsize(out_path)
        flag = "OK" if size < BUDGET_BYTES else "OVER-BUDGET"
        print(f"wrote {out_path} ({size} bytes) [{flag}]")
        if size >= BUDGET_BYTES:
            print("  警告：单张 ≥1.5MB，需降色深 / 压缩或降到 1024×512", flush=True)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
