#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
落文 · 地形数据层共享工具（纯标准库；不改 Kotlin；可离线重跑）
================================================================

为什么有这一件：R1 世界层 / R2 中国层 / R3 战场层 / 2D-3D 同高校验共用同一套
Terrarium 解码、几何投影、取数与台账口径，避免各脚本各写一份公式导致口径漂移。

编码契约（与 HeightMapDecoder 同一基准，不许另立公式）：
  elevation = R*256 + G + B/256 - 32768   （米；PNG RGB 8-bit，256×256）

口径边界：
  - 只产数据与校验；装载 / 采样 / 法线 / 缓动属 app 侧单。
  - 源片坏点只登记不改写；不许插值编造高程，不许邻域均值补窟窿。
  - 联网白名单：s3.amazonaws.com/elevation-tiles-prod 与 *.nasa.gov，其余拒绝。
"""

import hashlib
import math
import struct
import sys
import urllib.error
import urllib.request
import zlib
from datetime import datetime, timedelta, timezone
from pathlib import Path
from urllib.parse import urlsplit

# ----------------------------------------------------------------------------
# 路径与常量
# ----------------------------------------------------------------------------

ROOT = Path(__file__).resolve().parent.parent
ASSET_ROOT = ROOT / "app" / "src" / "main" / "assets" / "map" / "heightmaps"
WORLD_ROOT = ASSET_ROOT / "world"
CN_ROOT = ASSET_ROOT / "cn"
BATTLE_ROOT = ASSET_ROOT / "battle"
CACHE_ROOT = ROOT / "data_scripts" / "_cache"

URL_TEMPLATE = "https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{z}/{x}/{y}.png"
UA = "luowen-terrain/2.0 (+local; Mapzen Terrarium snapshot)"
TILE_SIZE = 256
# 物理高程硬区间（米）：深海海沟到高山；越界像素登记进 _defects.tsv。
ELEV_MIN = -12000.0
ELEV_MAX = 9000.0
TIMEOUT = 25
RETRIES = 3  # 单瓦片失败重试次数（任务硬线：三次）
VALID_LAT = 85.05112878

# 联网白名单：主机精确匹配 S3 高程桶；或域名后缀 nasa.gov。
ALLOWED_HOST_EXACT = ("s3.amazonaws.com",)
ALLOWED_HOST_SUFFIX = "nasa.gov"
ALLOWED_PATH_PREFIX = "/elevation-tiles-prod"

CN_BBOX = {"west": 73.0, "east": 135.5, "north": 54.5, "south": 3.0}
# 南界 3.0°N 覆盖曾母暗沙（约 3.97°N）；台湾、海南、南海诸岛均在框内。


def snapshot_root() -> Path:
    """当日 Terrarium 快照目录（离线分支由调用方 glob 最新一条）。"""
    today = datetime.now(timezone(timedelta(hours=8))).strftime("%Y%m%d")
    return CACHE_ROOT / f"terrarium-{today}"


def allow_url(url: str) -> bool:
    """白名单门禁：非 S3 高程桶、非 nasa.gov 域名一律拒绝（任务硬约束）。

    为什么用 urlsplit：Python 3.12 的 ``urllib.request.Request`` 没有
    ``.hostname`` / ``.path`` 属性（实为 ``.host`` / ``.selector``），旧写法
    取属性抛 AttributeError 被吞成「一律拒绝」；urlsplit 直接解析 URL 字符串，
    不依赖 Request 内部属性，跨版本稳定。
    """
    try:
        u = urlsplit(url)
    except Exception:
        return False
    host = (u.hostname or "").lower()
    path = u.path or ""
    if host in ALLOWED_HOST_EXACT:
        return path.startswith(ALLOWED_PATH_PREFIX)
    return host == ALLOWED_HOST_SUFFIX or host.endswith("." + ALLOWED_HOST_SUFFIX)


def sha256_bytes(b: bytes) -> str:
    return hashlib.sha256(b).hexdigest()


# ----------------------------------------------------------------------------
# Web Mercator 瓦片几何
# ----------------------------------------------------------------------------


def tile_bounds(z: int, x: int, y: int):
    """瓦片经纬度边界：(lon_w, lat_n, lon_e, lat_s)。"""
    n = 2 ** z
    lon_w = x / n * 360.0 - 180.0
    lon_e = (x + 1) / n * 360.0 - 180.0
    lat_n = math.degrees(math.atan(math.sinh(math.pi * (1 - 2 * y / n))))
    lat_s = math.degrees(math.atan(math.sinh(math.pi * (1 - 2 * (y + 1) / n))))
    return lon_w, lat_n, lon_e, lat_s


def lonlat_to_tile(lon: float, lat: float, z: int):
    """经纬度 → 瓦片 (x, y)；越界纬度钳到 Web Mercator 有效边界。"""
    n = 2 ** z
    lat = max(-VALID_LAT, min(VALID_LAT, lat))
    x = int(math.floor((lon + 180.0) / 360.0 * n))
    x = max(0, min(n - 1, x))
    y = int(math.floor(
        (1 - math.log(math.tan(math.radians(lat)) + 1 / math.cos(math.radians(lat)))
         / math.pi) / 2 * n))
    y = max(0, min(n - 1, y))
    return x, y


def cn_tile_range(z: int):
    """中国层 bbox 覆盖的瓦片坐标清单（x 由西到东，y 由北到南）。"""
    n = 2 ** z

    def xt(lon):
        return min(n - 1, max(0, int(math.floor((lon + 180) / 360 * n))))

    def yt(lat):
        return min(n - 1, max(0, int(math.floor(
            (1 - math.log(math.tan(math.radians(lat)) + 1 / math.cos(math.radians(lat)))
             / math.pi) / 2 * n))))

    x0, x1 = xt(CN_BBOX["west"]), xt(CN_BBOX["east"])
    y0, y1 = yt(CN_BBOX["north"]), yt(CN_BBOX["south"])
    return [(x, y) for y in range(y0, y1 + 1) for x in range(x0, x1 + 1)]


# ----------------------------------------------------------------------------
# 纯标准库 PNG 解码（8-bit 非隔行；灰度 / RGB / 调色板 / GA / RGBA）
# ----------------------------------------------------------------------------


def _paeth(a: int, b: int, c: int) -> int:
    p = a + b - c
    pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
    return a if pa <= pb and pa <= pc else (b if pb <= pc else c)


def decode_png(buf: bytes):
    """返回 (w, h, channels, pixel bytearray)；不依赖 Pillow / imagemagick。"""
    if buf[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError("not a PNG signature")
    pos = 8
    idat = b""
    ihdr = None
    plte = b""
    while pos < len(buf):
        ln = struct.unpack(">I", buf[pos:pos + 4])[0]
        typ = buf[pos + 4:pos + 8]
        chunk = buf[pos + 8:pos + 8 + ln]
        if typ == b"IHDR":
            ihdr = struct.unpack(">IIBBBBB", chunk)
        elif typ == b"PLTE":
            plte = chunk
        elif typ == b"IDAT":
            idat += chunk
        elif typ == b"IEND":
            break
        pos += 12 + ln
    if ihdr is None:
        raise ValueError("missing IHDR")
    w, h, bd, ct, _comp, _filt, inter = ihdr
    if bd != 8 or inter != 0:
        raise ValueError(f"unsupported bitdepth={bd} interlace={inter}")
    ch = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[ct]
    raw = zlib.decompress(idat)
    stride = w * ch
    out = bytearray(h * stride)
    prev = bytearray(stride)
    p = 0
    for r in range(h):
        f = raw[p]
        p += 1
        line = bytearray(raw[p:p + stride])
        p += stride
        for i in range(stride):
            a = line[i - ch] if i >= ch else 0
            b = prev[i]
            c = prev[i - ch] if i >= ch else 0
            if f == 1:
                line[i] = (line[i] + a) & 255
            elif f == 2:
                line[i] = (line[i] + b) & 255
            elif f == 3:
                line[i] = (line[i] + ((a + b) // 2)) & 255
            elif f == 4:
                line[i] = (line[i] + _paeth(a, b, c)) & 255
            elif f != 0:
                raise ValueError(f"unknown PNG filter {f}")
        out[r * stride:r * stride + stride] = line
        prev = line
    if ct == 3:  # 调色板索引展开为 RGB
        rgb = bytearray(w * h * 3)
        for i, idx in enumerate(out):
            rgb[i * 3:i * 3 + 3] = plte[idx * 3:idx * 3 + 3]
        return w, h, 3, rgb
    return w, h, ch, out


def pixel_elev(px: bytearray, ch: int, i: int) -> float:
    """按 Terrarium 公式解一个像素的高程（米）。"""
    if ch == 1 or ch == 2:
        r = g = b = px[i]
    else:
        r, g, b = px[i], px[i + 1], px[i + 2]
    return r * 256 + g + b / 256.0 - 32768.0


def scan_tile(body: bytes):
    """返回 (w,h,ch,min,max,mean,center,defects)。

    defects：物理区间外的像素（源片坏点，逐条登记，不改写源片）。
    """
    w, h, ch, px = decode_png(body)
    n = len(px) // ch
    mn, mx, acc = 1e18, -1e18, 0.0
    defects = []
    for ry in range(h):
        for rx in range(w):
            i = (ry * w + rx) * ch
            e = pixel_elev(px, ch, i)
            mn = min(mn, e)
            mx = max(mx, e)
            acc += e
            if e < ELEV_MIN or e > ELEV_MAX:
                rgb = (px[i], px[i + 1] if ch >= 3 else px[i],
                       px[i + 2] if ch >= 3 else px[i])
                defects.append((rx, ry, rgb, round(e, 1)))
    ci = ((h // 2) * w + (w // 2)) * ch
    center = pixel_elev(px, ch, ci)
    return w, h, ch, mn, mx, acc / n, center, defects


def bilinear_elev(px: bytearray, ch: int, w: int, h: int, fx: float, fy: float) -> float:
    """瓦片内双线性采样；fx/fy 为像素坐标（0..w-1 / 0..h-1）。"""
    fx = max(0.0, min(w - 1.001, fx))
    fy = max(0.0, min(h - 1.001, fy))
    ix, iy = int(math.floor(fx)), int(math.floor(fy))
    fu, fv = fx - ix, fy - iy

    def g(ixx, iyy):
        return pixel_elev(px, ch, (iyy * w + ixx) * ch)

    return (g(ix, iy) * (1 - fu) * (1 - fv) + g(ix + 1, iy) * fu * (1 - fv)
            + g(ix, iy + 1) * (1 - fu) * fv + g(ix + 1, iy + 1) * fu * fv)


# ----------------------------------------------------------------------------
# 取数（快照优先；在线回源；白名单门禁；三次重试；坏片不进缓存）
# ----------------------------------------------------------------------------


def http_get(url: str) -> bytes:
    """带三次重试的 GET；非白名单 URL 直接拒绝。返回原始字节。"""
    if not allow_url(url):
        raise RuntimeError(f"url_not_allowed: {url}")
    last = "fetch_failed"
    for attempt in range(RETRIES):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": UA})
            with urllib.request.urlopen(req, timeout=TIMEOUT) as resp:
                return resp.read()
        except urllib.error.HTTPError as e:
            last = f"http_{e.code}"
            if e.code == 404:
                break
        except Exception as e:  # 超时 / 代理断连等网络层异常允许重试
            last = type(e).__name__
    raise RuntimeError(last)


def fetch_tile(z: int, x: int, y: int, offline: bool, snap_root: Path):
    """返回 (body, reason)；body 为 None 时 reason 记录缺口成因。

    快照命中不回源；在线先验可解码再落快照，坏片不进缓存。
    """
    snap = snap_root / f"z{z}" / str(x) / f"{y}.png"
    if snap.exists() and snap.stat().st_size > 0:
        return snap.read_bytes(), "snapshot"
    if offline:
        return None, "offline_missing"
    url = URL_TEMPLATE.format(z=z, x=x, y=y)
    try:
        body = http_get(url)
        decode_png(body)  # 先验可解码再落快照
        snap.parent.mkdir(parents=True, exist_ok=True)
        snap.write_bytes(body)
        return body, "downloaded"
    except Exception as e:
        msg = str(e) or type(e).__name__
        return None, f"fetch_error:{msg}"


def read_deployed_tile(root: Path, z: int, x: int, y: int):
    """读已部署瓦片；命名沿用 R1 扁平口径 ``{x}_{y}.png``。"""
    p = root / f"z{z}" / f"{x}_{y}.png"
    if p.exists():
        return p.read_bytes()
    return None


# ----------------------------------------------------------------------------
# 自测：放行 / 拒绝各一例；`python3 terrain_common.py --self-test`
# ----------------------------------------------------------------------------


def _self_test() -> int:
    allowed = URL_TEMPLATE.format(z=6, x=44, y=20)
    assert allow_url(allowed), f"白名单 S3 高程片应放行: {allowed}"
    denied_host = "https://example.com/elevation-tiles-prod/terrarium/6/44/20.png"
    assert not allow_url(denied_host), "非白名单主机应拒绝"
    denied_path = "https://s3.amazonaws.com/other-bucket/6/44/20.png"
    assert not allow_url(denied_path), "S3 非高程桶路径应拒绝"
    print("terrain_common self-test OK: 放行 1 例 / 拒绝 2 例")
    return 0


if __name__ == "__main__":
    import argparse

    ap = argparse.ArgumentParser(description="地形共享模块自测")
    ap.add_argument("--self-test", action="store_true", help="跑白名单放行/拒绝断言")
    _args = ap.parse_args()
    if _args.self_test:
        sys.exit(_self_test())
    sys.exit(0)
