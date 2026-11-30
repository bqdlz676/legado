# -*- coding: utf-8 -*-
"""
gen_blocks.py — 原型验证样例：2.5D 轮廓挤出体块顶点表（自研紧凑二进制，路线一）。

口径对齐渲染稿 §3.2：
- 不用 glTF；每栋 = 头部（环点数、层数、底/顶高程、角色色 token 索引）+ 顶点序列；
- 每顶点 2×int16(lng, lat) + 1×int16(y) = 6B；经纬度按园界 bbox 线性量化到
  0..32767，y 按世界单位 ×100 量化（int16，±327.67 单位量程）。
- 挤出：底环 + 每道楼层环 + 顶环；环上点位复用，不重复存侧面三角。

文件布局（小端）：
  文件头 16B: magic "BPR1" | u16 version | u16 prismCount | i16 reserved[4]
  每栋记录头 32B:
    u16 nRing | u16 layers | i16 baseYq | i16 topYq | u8 token | u8 pad[23]
  顶点序列: V = nRing × (layers + 1) 个顶点, 每顶点 <hhh 6B

输出三个不同规模样例（小/中/大院落），顶点数各不相同。
"""

import math
import os
import struct

HERE = os.path.dirname(os.path.abspath(__file__))

# 虚构园界 bbox（仅用于量化范围；接入时按真实园界替换，见研究稿接入清单）
WEST, EAST = 116.300, 116.320
SOUTH, NORTH = 39.900, 39.920

Y_SCALE = 100  # 世界单位 → int16 量化倍率


def q_lng(lng: float) -> int:
    return round((lng - WEST) / (EAST - WEST) * 32767)


def q_lat(lat: float) -> int:
    return round((lat - SOUTH) / (NORTH - SOUTH) * 32767)


def ellipse_ring(cx: float, cy: float, rx: float, ry: float, n: int):
    """椭圆环 n 点（CCW）；rx/ry 为经纬度方向半长。"""
    return [
        (cx + rx * math.cos(2 * math.pi * i / n),
         cy + ry * math.sin(2 * math.pi * i / n))
        for i in range(n)
    ]


def make_prism(ring, layers: int, floor_h: float, token: int):
    """挤出一栋棱柱：返回 (record_header_bytes, vertices[(qlng, qlat, qyq)], vcount)。"""
    n = len(ring)
    base_y = 0.0
    top_y = layers * floor_h
    rings = layers + 1
    vertices = []
    for r in range(rings):
        y = base_y + (top_y - base_y) * r / layers
        yq = round(y * Y_SCALE)
        for (lng, lat) in ring:
            vertices.append((q_lng(lng), q_lat(lat), yq))
    header = struct.pack(
        "<HHhhB23x",
        n, layers, round(base_y * Y_SCALE), round(top_y * Y_SCALE), token & 0xFF,
    )
    return header, vertices, n * rings


# 三个样例：(文件名, 描述, [(环中心经, 纬, rx, ry, 环点数, 层数, 层高世界单位, token)])
SAMPLES = [
    (
        "block_sample_small.bin", "小院落：3 栋房屋 + 1 道院墙环",
        [
            (116.306, 39.914, 0.0016, 0.0012, 16, 1, 3.0, 1),
            (116.314, 39.914, 0.0014, 0.0010, 16, 1, 3.0, 1),
            (116.310, 39.906, 0.0018, 0.0012, 20, 2, 3.0, 2),
            (116.310, 39.910, 0.0070, 0.0070, 48, 1, 1.2, 3),  # 院墙
        ],
    ),
    (
        "block_sample_medium.bin", "中型院落：5 栋房屋 + 1 道院墙环",
        [
            (116.305, 39.915, 0.0016, 0.0012, 16, 1, 3.0, 1),
            (116.315, 39.915, 0.0016, 0.0012, 16, 2, 3.0, 2),
            (116.305, 39.906, 0.0015, 0.0011, 20, 1, 3.0, 1),
            (116.315, 39.906, 0.0015, 0.0011, 20, 2, 3.0, 2),
            (116.310, 39.910, 0.0020, 0.0014, 20, 2, 3.2, 2),
            (116.310, 39.910, 0.0080, 0.0080, 56, 1, 1.2, 3),  # 院墙
        ],
    ),
    (
        "block_sample_large.bin", "大型院落：8 栋房屋 + 1 道院墙环",
        [
            (116.304, 39.916, 0.0014, 0.0010, 16, 1, 3.0, 1),
            (116.310, 39.916, 0.0014, 0.0010, 16, 2, 3.0, 2),
            (116.316, 39.916, 0.0014, 0.0010, 16, 1, 3.0, 1),
            (116.304, 39.905, 0.0014, 0.0010, 20, 2, 3.0, 2),
            (116.310, 39.905, 0.0016, 0.0011, 20, 2, 3.2, 2),
            (116.316, 39.905, 0.0014, 0.0010, 20, 1, 3.0, 1),
            (116.307, 39.910, 0.0012, 0.0009, 16, 1, 2.8, 4),
            (116.313, 39.910, 0.0012, 0.0009, 16, 1, 2.8, 4),
            (116.310, 39.910, 0.0085, 0.0085, 64, 1, 1.2, 3),  # 院墙
        ],
    ),
]


def build_file(prisms):
    records = []
    total_v = 0
    for (cx, cy, rx, ry, n, layers, floor_h, token) in prisms:
        ring = ellipse_ring(cx, cy, rx, ry, n)
        header, verts, vc = make_prism(ring, layers, floor_h, token)
        records.append(header)
        records.append(b"".join(struct.pack("<hhh", *v) for v in verts))
        total_v += vc
    file_head = struct.pack("<4sHH8x", b"BPR1", 1, len(prisms))
    blob = file_head + b"".join(records)
    return blob, total_v, len(prisms)


def main():
    for (name, desc, prisms) in SAMPLES:
        blob, vcount, pc = build_file(prisms)
        out = os.path.join(HERE, name)
        with open(out, "wb") as f:
            f.write(blob)
        body = len(blob) - 16 - pc * 32
        print(f"out={out}")
        print(f"desc={desc}")
        print(f"prisms={pc} vertices={vcount} file_bytes={len(blob)}")
        print(f"header_bytes(file+records)={16 + pc * 32} body_vertex_bytes={body}")
        print(f"bytes_per_vertex={len(blob) / vcount:.3f} body_bytes_per_vertex={body / vcount:.3f}")


if __name__ == "__main__":
    main()
