#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 陆地边缘掩码与距陆距离派生件构建脚本（离线可重跑；幂等；不联网）。

职责（切片-19:33「浅海/海岸：离陆地 3 像素内的海洋格颜色变浅，数据从卫星图的
陆地边缘自动算」；本件是 O-13 第二段派生数据，只产数据，不改 Kotlin）：

  1. 以 z2（2048×1024，等距柱面）为基准网格，把
     `data_scripts/_cache/ne_10m_admin_0_countries.geojson` 的陆地面几何栅格化：
       - `landmask_z2.png`：灰度可视化（255=陆，0=海）；
       - `landmask_z2.bin`：每像素 1 字节，行优先，1=陆，0=海（机器可读正本）；
       - `coastal_distance_z2.bin`：uint8，海洋像素到最近陆地的四邻域网格距离
         （单位像素，上限 255；陆地像素写 0）。
  2. 落 `landmask_manifest.json`：网格宽高、投影口径、源多边形文件名与 sha256、
     两件二进制（及 PNG）的字节与 sha256、距离单位与截断值、浅海阈值常量位、
     抽样点与构建期观测值。
  3. `--check`：只校验不写盘——manifest 与盘上文件 sha256 一致、bin 字节数 =
     宽×高、陆地占比落在合理区间、抽样点全过、距离场与独立三圈膨胀结果一致。

边界纪律：
  - 只读 `_cache/` 既有快照与盘上既有资产；不联网、不跑 gradle/javac/kotlinc。
  - 几何栅格化用纯标准库射线扫描线；PNG 写出用 Pillow（环境已装 10.4.0）。
  - 湖/内水：admin_0 多边形自带的孔洞（大型湖）按海处理；未进孔洞的内陆水体
    在本层仍记为陆。浅海着色只作用于近岸海洋格，内陆水不参与，R1 可接受。
  - 距离为等距柱面网格上的四邻域曼哈顿距离；高纬经度方向被投影压缩，地面公里
    数随纬度变化，manifest 与报告均注明口径。

退出码：
  0 = 构建/核对成功；1 = 产物校验失败；2 = 源多边形缺失（离线未生成，非错误态）。
"""

import datetime as _dt
import hashlib
import json
import math
import random
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CACHE = ROOT / "data_scripts" / "_cache"
OUT_DIR = ROOT / "app" / "src" / "main" / "assets" / "map" / "satellite"
MANIFEST_PATH = OUT_DIR / "landmask_manifest.json"

SOURCE_FILE = "ne_10m_admin_0_countries.geojson"

# 基准网格：与卫星金字塔 z2 同幅（2048×1024，全球等距柱面 2:1）。
WIDTH = 2048
HEIGHT = 1024
LAND = 1
SEA = 0
DIST_CAP = 255                 # uint8 上限；超出按 255 截断
SHALLOW_THRESHOLD = 3          # 切片-19:33：离陆地 3 像素内的海洋格记浅海
SAMPLE_SEED = 20261202         # 固定随机种子，抽样可复现
OCEAN_SAMPLE_COUNT = 10

# 陆地占比合理区间：地球表面陆地约 0.29；等距柱面把高纬陆地横向拉伸，南极环带
# 被放大，故上界放宽到 0.40；下界 0.24 用于拦截「大陆整片缺失」类栅格化事故。
LAND_RATIO_MIN = 0.24
LAND_RATIO_MAX = 0.40

# 已知陆地点（常识锚点；构建与 --check 都在对应像素上复核 mask=1）。
LAND_POINTS = [
    ("北京", 116.4074, 39.9042),
    ("上海", 121.4737, 31.2304),
    ("东京", 139.6917, 35.6895),
    ("纽约", -74.0060, 40.7128),
    ("开罗", 31.2357, 30.0444),
    ("悉尼", 151.2093, -33.8688),
    ("莫斯科", 37.6173, 55.7558),
    ("伦敦", -0.1278, 51.5074),
    ("圣保罗", -46.6333, -23.5505),
    ("开普敦", 18.4241, -33.9249),
]

NEIGHBORS = ((1, 0), (-1, 0), (0, 1), (0, -1))


def iso_now() -> str:
    return _dt.datetime.now().astimezone().isoformat(timespec="seconds")


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def source_path() -> Path:
    return CACHE / SOURCE_FILE


def lonlat_to_colrow(lon: float, lat: float) -> tuple[int, int]:
    """经纬度 -> 像素行列；越界钳制到网格内。"""
    col = int((lon + 180.0) / 360.0 * WIDTH)
    row = int((90.0 - lat) / 180.0 * HEIGHT)
    col = min(max(col, 0), WIDTH - 1)
    row = min(max(row, 0), HEIGHT - 1)
    return col, row


def rasterize_land(geojson: dict) -> bytearray:
    """扫描线偶数奇校验栅格化全部陆地面；返回行优先 mask（1=陆，0=海）。"""
    mask = bytearray(WIDTH * HEIGHT)
    row_center_lat = [90.0 - (r + 0.5) / HEIGHT * 180.0 for r in range(HEIGHT)]

    polygons = []
    for feat in geojson["features"]:
        geom = feat["geometry"]
        if geom["type"] == "Polygon":
            polygons.append(geom["coordinates"])
        elif geom["type"] == "MultiPolygon":
            polygons.extend(geom["coordinates"])

    for poly in polygons:
        rows: dict[int, list[float]] = {}
        for ring in poly:
            n = len(ring)
            for i in range(n):
                lon1, lat1 = ring[i]
                lon2, lat2 = ring[(i + 1) % n]
                if lat1 == lat2:
                    continue
                lo, hi = (lat1, lat2) if lat1 < lat2 else (lat2, lat1)
                r_lo = max(0, int(math.floor((90.0 - hi) / 180.0 * HEIGHT)))
                r_hi = min(HEIGHT - 1, int(math.floor((90.0 - lo) / 180.0 * HEIGHT)))
                for r in range(r_lo, r_hi + 1):
                    lat_c = row_center_lat[r]
                    if not (lo < lat_c < hi):
                        continue
                    t = (lat_c - lat1) / (lat2 - lat1)
                    lon = lon1 + t * (lon2 - lon1)
                    x = (lon + 180.0) / 360.0 * WIDTH
                    rows.setdefault(r, []).append(x)

        for r, xs in rows.items():
            xs.sort()
            xs = [min(max(x, 0.0), WIDTH - 1e-9) for x in xs]
            for k in range(0, len(xs) - 1, 2):
                x0, x1 = xs[k], xs[k + 1]
                c0 = max(0, int(math.ceil(x0 - 0.5)))
                c1 = min(WIDTH - 1, int(math.floor(x1 - 0.5)))
                if c1 < c0:
                    continue
                base = r * WIDTH
                for c in range(c0, c1 + 1):
                    mask[base + c] = LAND
    return mask


def distance_field(mask: bytearray) -> bytearray:
    """两遍动态规划求四邻域网格距离；陆地 0，海洋截断到 255。

    口径：候选距离只能来自「邻域距离 + 1」；像素自身当前值参与取小，但不许再 +1
    （后向遍历时若把自身值也加 1，沿海一圈会被整体抬高 1，曾导致距陆距离偏长）。
    """
    dist = bytearray(DIST_CAP for _ in range(WIDTH * HEIGHT))
    for i, v in enumerate(mask):
        if v == LAND:
            dist[i] = 0

    # 前向：上、左
    for r in range(HEIGHT):
        base = r * WIDTH
        for c in range(WIDTH):
            i = base + c
            if mask[i] == LAND:
                continue
            best = dist[i]
            if c > 0:
                best = min(best, dist[i - 1] + 1)
            if r > 0:
                best = min(best, dist[i - WIDTH] + 1)
            dist[i] = min(DIST_CAP, best)

    # 后向：下、右
    for r in range(HEIGHT - 1, -1, -1):
        base = r * WIDTH
        for c in range(WIDTH - 1, -1, -1):
            i = base + c
            if mask[i] == LAND:
                continue
            best = dist[i]
            if c < WIDTH - 1:
                best = min(best, dist[i + 1] + 1)
            if r < HEIGHT - 1:
                best = min(best, dist[i + WIDTH] + 1)
            dist[i] = min(DIST_CAP, best)
    return dist


def shallow_from_dilation(mask: bytearray, rings: int) -> bytearray:
    """独立口径：从陆地起逐圈四邻域膨胀 rings 圈，返回浅海格标记（复核距离场用）。"""
    visited = bytearray(mask)  # 陆地已标记访问
    shallow = bytearray(WIDTH * HEIGHT)
    frontier = [i for i, v in enumerate(mask) if v == LAND]
    for _ in range(rings):
        nxt: list[int] = []
        for i in frontier:
            r, c = divmod(i, WIDTH)
            for dr, dc in NEIGHBORS:
                nr, nc = r + dr, c + dc
                if not (0 <= nr < HEIGHT and 0 <= nc < WIDTH):
                    continue
                j = nr * WIDTH + nc
                if visited[j] == SEA:
                    visited[j] = LAND
                    shallow[j] = LAND
                    nxt.append(j)
        frontier = nxt
    return shallow


def nearby_land_count(mask: bytearray, col: int, row: int, radius: int = 1) -> int:
    """3×3（默认半径 1）邻域内陆地像素计数；沿海城市在 z2 分辨率下中心像素可能
    被离散化挤到近海，复核时以邻域是否出现陆地为准，避免把岸线城市误判成缺陆。"""
    count = 0
    for dr in range(-radius, radius + 1):
        for dc in range(-radius, radius + 1):
            nr, nc = row + dr, col + dc
            if 0 <= nr < HEIGHT and 0 <= nc < WIDTH:
                count += mask[nr * WIDTH + nc]
    return count


def collect_samples(mask: bytearray, dist: bytearray) -> dict:
    samples = {"seed": SAMPLE_SEED, "landPoints": [], "oceanPoints": []}
    for name, lon, lat in LAND_POINTS:
        col, row = lonlat_to_colrow(lon, lat)
        i = row * WIDTH + col
        samples["landPoints"].append({
            "name": name, "lon": lon, "lat": lat,
            "col": col, "row": row, "mask": mask[i],
            "nearbyLandCount": nearby_land_count(mask, col, row),
            "distance": dist[i],
            "expectedMask": LAND,
        })
    rng = random.Random(SAMPLE_SEED)
    seen: set[int] = set()
    while len(samples["oceanPoints"]) < OCEAN_SAMPLE_COUNT:
        col = rng.randrange(WIDTH)
        row = rng.randrange(HEIGHT)
        i = row * WIDTH + col
        if i in seen or mask[i] != SEA:
            continue
        seen.add(i)
        lon = (col + 0.5) / WIDTH * 360.0 - 180.0
        lat = 90.0 - (row + 0.5) / HEIGHT * 180.0
        samples["oceanPoints"].append({
            "col": col, "row": row,
            "lon": round(lon, 5), "lat": round(lat, 5),
            "mask": mask[i], "distance": dist[i], "expectedMask": SEA,
        })
    return samples


def write_png(mask: bytearray, png_path: Path) -> None:
    # 延迟导入：栅格化与校验路径不依赖 Pillow；仅落 PNG 时需要。
    from PIL import Image
    gray = bytes(255 if v == LAND else 0 for v in mask)
    Image.frombytes("L", (WIDTH, HEIGHT), gray).save(png_path, format="PNG", optimize=True)


def build() -> int:
    src = source_path()
    if not src.is_file():
        print(f"[build-landmask] 源多边形缺失：{src}", file=sys.stderr)
        sys.exit(2)

    geojson = json.loads(src.read_text(encoding="utf-8"))
    mask = rasterize_land(geojson)
    dist = distance_field(mask)
    samples = collect_samples(mask, dist)

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    png_path = OUT_DIR / "landmask_z2.png"
    mask_bin = OUT_DIR / "landmask_z2.bin"
    dist_bin = OUT_DIR / "coastal_distance_z2.bin"

    mask_bin.write_bytes(bytes(mask))
    dist_bin.write_bytes(bytes(dist))
    write_png(mask, png_path)

    land_count = sum(mask)
    manifest = {
        "generator": "data_scripts/build-landmask.py",
        "generatedAtISO": iso_now(),
        "grid": {
            "width": WIDTH,
            "height": HEIGHT,
            "projection": "equirectangular",
            "longitudeRange": [-180, 180],
            "latitudeRange": [90, -90],
            "pixelOrder": "row-major, row 0 = north edge",
            "referenceLevel": "z2（与卫星金字塔 z2 同幅）",
        },
        "sourcePolygon": {
            "file": SOURCE_FILE,
            "bytes": src.stat().st_size,
            "sha256": sha256_file(src),
            "license": "Public Domain（Natural Earth 10m Admin-0 Countries）",
        },
        "landmask": {
            "pngFile": png_path.name,
            "pngBytes": png_path.stat().st_size,
            "pngSha256": sha256_file(png_path),
            "binFile": mask_bin.name,
            "binBytes": mask_bin.stat().st_size,
            "binSha256": sha256_file(mask_bin),
            "binEncoding": "uint8 row-major; 1=land, 0=sea",
            "pngEncoding": "grayscale L; 255=land, 0=sea（bin 的可视化副本）",
        },
        "distance": {
            "binFile": dist_bin.name,
            "binBytes": dist_bin.stat().st_size,
            "binSha256": sha256_file(dist_bin),
            "binEncoding": "uint8 row-major; sea pixel 4-connected grid distance to nearest land; land pixel = 0",
            "unit": "pixel",
            "connectivity": "4-connected Manhattan",
            "cap": DIST_CAP,
        },
        "shallowSea": {
            "thresholdPixels": SHALLOW_THRESHOLD,
            "color": "#3A7A8A",
            "specRef": "切片-19:33 离陆地 3 像素内的海洋格变浅（turquoise）",
        },
        "landRatio": {
            "landPixels": land_count,
            "totalPixels": WIDTH * HEIGHT,
            "ratio": round(land_count / (WIDTH * HEIGHT), 6),
            "reasonableRange": [LAND_RATIO_MIN, LAND_RATIO_MAX],
        },
        "samples": samples,
    }
    MANIFEST_PATH.write_text(
        json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    print(f"[build-landmask] 落档完成：{OUT_DIR}（陆地像素 {land_count}，"
          f"占比 {land_count / (WIDTH * HEIGHT):.4f}）")
    return 0


def _load_bins(manifest: dict) -> tuple[bytearray, bytearray, list[str]]:
    problems: list[str] = []
    mask_path = OUT_DIR / manifest["landmask"]["binFile"]
    dist_path = OUT_DIR / manifest["distance"]["binFile"]
    png_path = OUT_DIR / manifest["landmask"]["pngFile"]
    for label, path, meta in (
        ("landmask_z2.png", png_path, manifest["landmask"]),
        ("landmask_z2.bin", mask_path, manifest["landmask"]),
        ("coastal_distance_z2.bin", dist_path, manifest["distance"]),
    ):
        if not path.is_file():
            problems.append(f"{label} 不在盘上")
            continue
        key_bytes = "pngBytes" if path.suffix == ".png" else "binBytes"
        key_sha = "pngSha256" if path.suffix == ".png" else "binSha256"
        if path.stat().st_size != meta[key_bytes]:
            problems.append(f"{label} 字节数与 manifest 不符")
        if sha256_file(path) != meta[key_sha]:
            problems.append(f"{label} sha256 与 manifest 不符")
    mask = bytearray(mask_path.read_bytes()) if mask_path.is_file() else bytearray()
    dist = bytearray(dist_path.read_bytes()) if dist_path.is_file() else bytearray()
    return mask, dist, problems


def check() -> int:
    src = source_path()
    if not src.is_file():
        print(f"[build-landmask] 源多边形缺失：{src}", file=sys.stderr)
        sys.exit(2)
    if not MANIFEST_PATH.is_file():
        print(f"[check] manifest 不存在：{MANIFEST_PATH}（未构建过）", file=sys.stderr)
        return 1

    manifest = json.loads(MANIFEST_PATH.read_text(encoding="utf-8"))
    problems: list[str] = []

    # 源多边形回源核对
    src_meta = manifest["sourcePolygon"]
    if src_meta["file"] != SOURCE_FILE:
        problems.append(f"manifest 源多边形文件名不符：{src_meta['file']}")
    if src.stat().st_size != src_meta["bytes"]:
        problems.append("源多边形字节数与 manifest 不符")
    if sha256_file(src) != src_meta["sha256"]:
        problems.append("源多边形 sha256 与 manifest 不符")

    mask, dist, bin_problems = _load_bins(manifest)
    problems.extend(bin_problems)

    total = WIDTH * HEIGHT
    if len(mask) != total:
        problems.append(f"landmask bin 字节数 {len(mask)} ≠ 宽×高 {total}")
    if len(dist) != total:
        problems.append(f"distance bin 字节数 {len(dist)} ≠ 宽×高 {total}")

    # 网格口径与阈值常量
    grid = manifest["grid"]
    if (grid["width"], grid["height"]) != (WIDTH, HEIGHT):
        problems.append(f"manifest 网格尺寸 {grid['width']}×{grid['height']} 不符")
    if manifest["shallowSea"]["thresholdPixels"] != SHALLOW_THRESHOLD:
        problems.append("浅海阈值常量与脚本不符")
    if manifest["distance"]["cap"] != DIST_CAP:
        problems.append("距离截断值与脚本不符")

    land_count = sum(mask) if mask else 0
    ratio = land_count / total if mask else 0.0
    if not (LAND_RATIO_MIN <= ratio <= LAND_RATIO_MAX):
        problems.append(f"陆地占比 {ratio:.4f} 落在合理区间 "
                        f"[{LAND_RATIO_MIN}, {LAND_RATIO_MAX}] 之外")

    # 距离场不变量：陆地 0；海洋 ≥1；浅海圈与独立三圈膨胀一致
    if mask and dist:
        for i, v in enumerate(mask):
            if v == LAND and dist[i] != 0:
                problems.append(f"陆地像素 {i} 距离非 0")
                break
            if v == SEA and dist[i] == 0:
                problems.append(f"海洋像素 {i} 距离为 0")
                break
        shallow = shallow_from_dilation(mask, SHALLOW_THRESHOLD)
        for i in range(total):
            expect = 1 if (SEA == mask[i] and 1 <= dist[i] <= SHALLOW_THRESHOLD) else 0
            if shallow[i] != expect:
                problems.append(f"浅海圈与距离场不一致：像素 {i}")
                break

    # 抽样点复核（manifest 构建期观测值与盘上当前 mask 一致）
    samples = manifest["samples"]
    for p in samples["landPoints"]:
        i = p["row"] * WIDTH + p["col"]
        nearby = nearby_land_count(mask, p["col"], p["row"]) if i < len(mask) else 0
        # 中心像素为陆，或 3×3 邻域出现陆地即算过；岸线城市允许中心被挤到近海一格。
        if i >= len(mask) or (mask[i] != p["expectedMask"] and nearby == 0):
            problems.append(f"陆地点 {p['name']} 抽样未过（mask={mask[i] if i < len(mask) else 'NA'}）")
        if p["mask"] != p["expectedMask"] and p["nearbyLandCount"] == 0:
            problems.append(f"陆地点 {p['name']} 构建期记录与期望不符")
    for p in samples["oceanPoints"]:
        i = p["row"] * WIDTH + p["col"]
        if i >= len(mask) or mask[i] != p["expectedMask"]:
            problems.append(f"海洋抽样点 ({p['col']},{p['row']}) 抽样未过")
        if p["mask"] != p["expectedMask"]:
            problems.append(f"海洋抽样点 ({p['col']},{p['row']}) 构建期记录与期望不符")

    if problems:
        for p in problems:
            print(f"[check] 失败：{p}", file=sys.stderr)
        return 1

    print(f"[check] 网格 {WIDTH}×{HEIGHT}；陆地像素 {land_count}，占比 {ratio:.4f}")
    print(f"[check] 源多边形 {SOURCE_FILE} sha256 {src_meta['sha256'][:12]}… OK")
    print(f"[check] landmask_z2.png {manifest['landmask']['pngBytes']} B / "
          f"landmask_z2.bin {manifest['landmask']['binBytes']} B / "
          f"coastal_distance_z2.bin {manifest['distance']['binBytes']} B，sha256 全部一致")
    print(f"[check] 浅海阈值 {SHALLOW_THRESHOLD} 像素；距离上限 {DIST_CAP}；"
          f"抽样陆地 {len(samples['landPoints'])} 点 + 海洋 {len(samples['oceanPoints'])} 点全过；"
          "距离场与独立三圈膨胀一致")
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
        print(f"[build-landmask] 意外错误：{type(exc).__name__}: {exc}", file=sys.stderr)
        sys.exit(1)
