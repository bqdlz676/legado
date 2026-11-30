# -*- coding: utf-8 -*-
"""
gen_heightmap.py — 原型验证样例：虚构园林 8-bit 灰度高度图（512x512）。

口径对齐既有 DEM 管线（DemTerrainLoader.kt / DemTerrainElevation.kt）：
- 单通道 8-bit 灰度 PNG，行优先，行 0 = 北缘（DemTerrainElevation.kt:48）；
- 灰度 g ∈ 0..255，运行时 m = g/255 × 7000m，y = m × 0.009（:67-78）；
  本脚本只产灰度栅格，不做米制/世界单位换算（换算在 Kotlin 侧）。
- 地形起伏（低频正弦叠加，模拟园内地势缓坡）+ 若干台地（矩形/圆形斑块，
  带柔化边缘，模拟台基/院落地坪）。

无外部依赖优先：仅用 PIL（环境已探测 PIL 10.4.0）；未装 PIL 时按止损口径
改写纯 Python 输出 PGM（P5），再离线转 PNG。
"""

import math
import os

from PIL import Image

SIZE = 512
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "garden_heightmap_512.png")

# 台地定义：(cx, cy, rx, ry, 目标灰度, 边缘柔化半径 px)
# cx/cy 为像素中心；坐标约定 x 向东、y 向南（行 0 = 北缘）。
TERRACES = [
    (150, 140, 90, 70, 150, 10),   # 主殿台基（高）
    (360, 180, 70, 55, 118, 10),   # 偏殿台基（中高）
    (200, 350, 80, 60, 100, 12),   # 后院地坪（中）
    (380, 380, 60, 50, 86, 12),    # 园圃台地（偏低）
]


def base_terrain(x: int, y: int) -> float:
    """低频缓坡起伏：两族正弦叠加，归一到 0..70 的灰度余量。"""
    nx = x / SIZE
    ny = y / SIZE
    v = (
        math.sin(nx * math.pi * 2.0 * 1.7 + 0.6)
        * math.cos(ny * math.pi * 2.0 * 1.3 + 1.1)
        + 0.5 * math.sin(nx * math.pi * 2.0 * 3.1 + ny * math.pi * 2.0 * 2.3)
    )
    # v ∈ [-1.5, 1.5] → 映射到 [18, 70]
    return 18.0 + (v + 1.5) / 3.0 * 52.0


def terrace_gray(cx, cy, rx, ry, tx, ramp, x, y):
    """椭圆形台地：内部 plateau 灰度 tx，边缘 ramp px 线性柔化；外部返回 None。"""
    dx = (x - cx) / rx
    dy = (y - cy) / ry
    d = math.hypot(dx, dy)
    if d <= 1.0:
        return tx
    if d <= 1.0 + ramp / min(rx, ry):
        t = (d - 1.0) / (ramp / min(rx, ry))
        # 边缘向内回落到 base 之外由调用方混合；此处返回过渡灰度
        return tx * (1.0 - t)
    return None


def main():
    img = Image.new("L", (SIZE, SIZE), 0)
    px = img.load()
    hist = [0] * 256
    gmin, gmax, gsum = 255, 0, 0

    for y in range(SIZE):
        for x in range(SIZE):
            g = base_terrain(x, y)
            for (cx, cy, rx, ry, tx, ramp) in TERRACES:
                tg = terrace_gray(cx, cy, rx, ry, tx, ramp, x, y)
                if tg is not None:
                    # 台地盖在缓坡之上：取两者较高者，边缘按 tg 过渡
                    g = max(g, tg)
            gi = int(round(max(0.0, min(255.0, g))))
            px[x, y] = gi
            hist[gi] += 1
            gmin = min(gmin, gi)
            gmax = max(gmax, gi)
            gsum += gi

    img.save(OUT, format="PNG", optimize=True)
    mean = gsum / (SIZE * SIZE)
    print(f"out={OUT}")
    print(f"size={SIZE}x{SIZE} mode=L(8-bit)")
    print(f"gray_min={gmin} gray_max={gmax} gray_mean={mean:.2f}")
    print(f"pixels={SIZE * SIZE}")


if __name__ == "__main__":
    main()
