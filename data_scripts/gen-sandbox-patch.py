#!/usr/bin/env python3
"""名著沙盘 · 局部高程补丁生成器（N-009 产图脚本）。

为什么手写 PNG 而不引 PIL：本仓禁本地编译、也尽量不引第三方运行依赖；
单通道 8 位灰度 PNG 用 zlib 手写只需 20 行，产物即 SyntheticTerrainElevation 能吃的数据。

产图口径（与 docs/规格-名著沙盘空间-v2.md §二 一字对齐）：
  灰度 v ∈ [0,255] → 米 m = -20 + (v/255) * (120 - (-20))
即 v=0 → 海拔 -20m（水面），v=255 → 海拔 120m（假山）。

用法：python3 data_scripts/gen-sandbox-patch.py
产物：app/src/main/assets/sandbox/patches/*.png（128×128，单通道）
"""
import math
import os
import struct
import zlib

OUT_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..",
                       "app", "src", "main", "assets", "sandbox", "patches")

SIDE = 128  # 128×128：C:261 的局部 patch 口径，显存与解码成本都可控


def write_gray_png(path, w, h, buf):
    """单通道 8 位灰度 PNG（color type 0）。buf 为 bytes，长度 w*h。"""
    raw = bytearray()
    for y in range(h):
        raw.append(0)  # 每行 filter type 0（None）
        raw += buf[y * w:(y + 1) * w]

    def chunk(tag, data):
        body = tag + data
        return (struct.pack(">I", len(data)) + body +
                struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF))

    ihdr = struct.pack(">IIBBBBB", w, h, 8, 0, 0, 0, 0)
    png = (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) +
           chunk(b"IDAT", zlib.compress(bytes(raw), 9)) + chunk(b"IEND", b""))
    with open(path, "wb") as f:
        f.write(png)


def heightfield(w, h, peaks, base=0.08):
    """若干高斯峰叠加成高度场。peaks: (cx, cy, amp, sx, sy)，坐标归一化 0..1。"""
    buf = bytearray(w * h)
    for y in range(h):
        for x in range(w):
            v = base
            for (cx, cy, amp, sx, sy) in peaks:
                dx = (x / w - cx) / sx
                dy = (y / h - cy) / sy
                v += amp * math.exp(-(dx * dx + dy * dy))
            buf[y * w + x] = 0 if v <= 0 else (255 if v >= 1 else int(v * 255))
    return bytes(buf)


# 四张补丁的地形意图（为什么这样布：每部只给一处主隆起 + 一至两处次隆起，
# 保证「地形隆起」这一视觉效果有主体，不会变成均匀起伏的噪声地毯）
PATCHES = {
    # 大观园：中部土山（稻香村一带为田，压低），东南水面压低
    "honglou_daguanyuan.png": [
        (0.50, 0.44, 0.62, 0.22, 0.20),
        (0.26, 0.62, 0.34, 0.18, 0.16),
        (0.72, 0.70, -0.30, 0.26, 0.18),
    ],
    # 三国中原：西部高原抬升，东部平原平坦（叙事主战场在平地）
    "sanguo_core.png": [
        (0.18, 0.50, 0.70, 0.24, 0.30),
        (0.42, 0.38, 0.28, 0.20, 0.18),
        (0.80, 0.60, 0.06, 0.30, 0.24),
    ],
    # 花果山：单峰高耸，四周低缓
    "xiyou_mountain.png": [
        (0.40, 0.42, 0.92, 0.16, 0.16),
        (0.62, 0.60, 0.30, 0.22, 0.20),
    ],
    # 梁山泊：四周岸线抬高、中部水面压到 0（泊）
    "shuihu_lake.png": [
        (0.50, 0.50, -0.55, 0.30, 0.26),
        (0.16, 0.20, 0.55, 0.18, 0.18),
        (0.84, 0.82, 0.45, 0.20, 0.20),
    ],
}


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    for name, peaks in PATCHES.items():
        buf = heightfield(SIDE, SIDE, peaks)
        path = os.path.join(OUT_DIR, name)
        write_gray_png(path, SIDE, SIDE, buf)
        lo = min(buf)
        hi = max(buf)
        lo_m = -20 + (lo / 255.0) * 140
        hi_m = -20 + (hi / 255.0) * 140
        print("%-26s %dx%d gray %3d..%3d → %6.1fm..%6.1fm" % (name, SIDE, SIDE, lo, hi, lo_m, hi_m))
    print("产出目录:", os.path.normpath(OUT_DIR))


if __name__ == "__main__":
    main()
