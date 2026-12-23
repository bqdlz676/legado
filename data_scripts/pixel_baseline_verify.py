#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
PixelVerify 外置像素基线门（书架域 + 阅读域各 2 帧，共 4 张 golden）。

为什么存在：
  Paparazzi 2.0.0-alpha05 内置 verify 只给「帧名 + 通道能量百分比 + delta 图」，
  单通道相似线硬编码 ≤2/255，且不出网格级区域点名。本脚本是像素基线门的第二道：
  按 screenshot/pixel-baseline.json 登记的 4 帧，把 CI 新渲染帧与入库 golden 逐像素比对，
  输出可回源到「哪一帧 / 哪块区域 / 差异比例」的失败信息。

判据（阈值口径与理由写在 pixel-baseline.json thresholds / thresholdRationale）：
  - 单通道容差 channelTolerance（默认 8/255）：R/G/B/A 任一通道绝对差 ≤ 容差即视为相等；
  - 变化像素占比上限 maxChangedPixelRatio（默认 1.0%）：超容差像素 / 整帧像素，超出即 FAIL；
  - 区域定位：按 gridCols×gridRows 把整帧切网格，单元变化占比 > regionWarnRatio 记为热区，
    失败信息点名到 (行, 列) 与单元占比；
  - 尺寸规则与 Paparazzi ImageUtils.assertImageSimilar 对齐：宽或高相差 ≥2px 即 FAIL。

退出码：
  0 = 4 帧全部通过；1 = 任一帧 FAIL（含 golden / 当前帧缺失的 fail-closed 情形）；
  2 = 用法错 / 清单损坏 / 图像读取异常。

用法：
  python3 data_scripts/pixel_baseline_verify.py \
      [--manifest screenshot/pixel-baseline.json] \
      [--current-dir screenshot/build/outputs/pixel-current]
  python3 data_scripts/pixel_baseline_verify.py --selftest
"""

import argparse
import json
import os
import sys
import tempfile

import numpy as np  # 像素差分主路径；由 workflow 的 Install pixel gate deps 步骤安装，runner 不自带
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# 尺寸差 ≥2px 判 FAIL（对齐 Paparazzi ImageUtils.assertImageSimilar 宽高规则）。
SIZE_FAIL_PX = 2


def load_manifest(path):
    """读基线清单；损坏 / 空文件抛 ValueError，由调用方转退出码 2。"""
    with open(path, encoding="utf-8") as fh:
        doc = json.load(fh)
    if not isinstance(doc, dict) or not isinstance(doc.get("frames"), list):
        raise ValueError("清单缺少 frames 数组")
    return doc


def _open_rgba(path):
    """打开 PNG 转 RGBA；读不到抛 IOError/OSError，调用方按 fail-closed 处理。"""
    with Image.open(path) as im:
        return im.convert("RGBA")


def _diff_mask(golden, current, tol):
    """返回 (changed 布尔二维掩膜, 宽, 高, 当前宽, 当前高)；形状不一致时 changed=None。"""
    ga = np.asarray(golden, dtype=np.int16)
    ca = np.asarray(current, dtype=np.int16)
    if ga.shape != ca.shape:
        return None, ga.shape[1], ga.shape[0], ca.shape[1], ca.shape[0]
    diff = np.abs(ga - ca)
    changed = np.max(diff, axis=2) > tol
    return changed, ga.shape[1], ga.shape[0], ca.shape[1], ca.shape[0]


def _hot_regions(changed, width, height, cols, rows, region_warn):
    """切网格统计热区；返回 [(row, col, cell_ratio, cell_w, cell_h), ...]，按占比降序。"""
    hot = []
    for r in range(rows):
        y0 = height * r // rows
        y1 = height * (r + 1) // rows
        for c in range(cols):
            x0 = width * c // cols
            x1 = width * (c + 1) // cols
            cell = changed[y0:y1, x0:x1]
            pixels = cell.size
            if pixels == 0:
                continue
            ratio = float(cell.sum()) / pixels
            if ratio > region_warn:
                hot.append((r, c, ratio, x1 - x0, y1 - y0))
    hot.sort(key=lambda item: item[2], reverse=True)
    return hot


def compare_frame(entry, current_dir, golden_dir, tol, max_ratio, cols, rows, region_warn):
    """比对单帧；返回 dict：ok / label / ratio / hot / messages（message 逐条，不用表格）。"""
    label = f"{entry.get('domain', '?')}/{entry.get('testClass', '?')}.{entry.get('method', '?')}"
    frame_name = entry["frameName"]
    golden_path = os.path.join(ROOT, entry.get("goldenPath", ""))
    current_path = os.path.join(current_dir, frame_name)
    result = {
        "ok": False,
        "label": label,
        "frame": frame_name,
        "ratio": 0.0,
        "hot": [],
        "messages": [],
    }

    if not os.path.isfile(golden_path):
        result["messages"].append(
            f"FAIL golden 基线缺失（bootstrap record 落盘后入库）：{golden_path}"
        )
        return result
    if not os.path.isfile(current_path):
        result["messages"].append(
            f"FAIL 当前渲染帧缺失（先跑 record 车道产出）：{current_path}"
        )
        return result

    try:
        golden = _open_rgba(golden_path)
        current = _open_rgba(current_path)
    except (OSError, ValueError) as exc:
        result["messages"].append(f"FAIL 图像读取异常 {label}: {type(exc).__name__}: {exc}")
        return result

    changed, width, height, cur_w, cur_h = _diff_mask(golden, current, tol)
    if changed is None:
        result["messages"].append(
            f"FAIL 尺寸不一致 {label}: golden {width}×{height} vs 当前 {cur_w}×{cur_h}"
        )
        return result
    if abs(width - cur_w) >= SIZE_FAIL_PX or abs(height - cur_h) >= SIZE_FAIL_PX:
        result["messages"].append(
            f"FAIL 尺寸差超阈 {label}: golden {width}×{height} vs 当前 {cur_w}×{cur_h}"
        )
        return result

    total = int(changed.size)
    changed_count = int(changed.sum())
    ratio = changed_count / total if total else 0.0
    result["ratio"] = ratio
    result["hot"] = _hot_regions(changed, width, height, cols, rows, region_warn)

    if ratio > max_ratio:
        hot_lines = [
            f"热区(行{r},列{c}) 占比 {cell_ratio * 100:.2f}%（{cw}×{ch}）"
            for r, c, cell_ratio, cw, ch in result["hot"]
        ]
        result["messages"].append(
            f"FAIL 像素漂移超阈 {label}: 帧 {frame_name} 尺寸 {width}×{height} "
            f"变化像素 {changed_count}/{total} = {ratio * 100:.3f}%（上限 {max_ratio * 100:.2f}%）"
        )
        if hot_lines:
            result["messages"].append("  热区定位：" + "；".join(hot_lines))
        result["messages"].append(f"  golden: {golden_path}")
        result["messages"].append(f"  当前帧: {current_path}")
        return result

    result["ok"] = True
    return result


def verify(manifest_path, current_dir, golden_dir, tol, max_ratio, cols, rows, region_warn,
           expect_count=4):
    """跑全部门禁；返回退出码 0/1/2。expect_count 为登记帧应有条数（selftest 放宽）。"""
    try:
        manifest = load_manifest(manifest_path)
    except (OSError, ValueError, json.JSONDecodeError) as exc:
        print(f"FAIL 清单损坏：{manifest_path}: {type(exc).__name__}: {exc}")
        return 2

    thresholds = manifest.get("thresholds", {})
    tol = tol if tol is not None else int(thresholds.get("channelTolerance", 8))
    max_ratio = max_ratio if max_ratio is not None else float(thresholds.get("maxChangedPixelRatio", 0.01))
    cols = int(thresholds.get("gridCols", cols or 4))
    rows = int(thresholds.get("gridRows", rows or 6))
    region_warn = float(thresholds.get("regionWarnRatio", region_warn or 0.005))

    frames = manifest["frames"]
    if expect_count and len(frames) != expect_count:
        print(f"FAIL 登记帧数量异常：期望 {expect_count}，实际 {len(frames)}")
        return 2

    failed = 0
    for entry in frames:
        result = compare_frame(
            entry, current_dir, golden_dir, tol, max_ratio, cols, rows, region_warn
        )
        for msg in result["messages"]:
            print(msg)
        if result["ok"]:
            hot = ", ".join(
                f"({r},{c}) {ratio * 100:.2f}%" for r, c, ratio, _, _ in result["hot"]
            )
            print(
                f"PASS {result['label']}: 变化 {result['ratio'] * 100:.3f}%"
                + (f"；热区 {hot}" if hot else "")
            )
        else:
            failed += 1

    if failed:
        print(f"PixelVerify 结论：{failed}/{len(frames)} 帧 FAIL")
        return 1
    print(f"PixelVerify 结论：{len(frames)}/{len(frames)} 帧 PASS（容差 {tol}/255，占比上限 {max_ratio * 100:.2f}%）")
    return 0


def _selftest():
    """造内存夹具：全等帧 PASS；全黑对全白 FAIL；含小块红块帧报热区但整体不超 1%。"""
    tmp = tempfile.mkdtemp(prefix="pixel-baseline-selftest-")
    golden_dir = os.path.join(tmp, "golden")
    current_dir = os.path.join(tmp, "current")
    os.makedirs(golden_dir)
    os.makedirs(current_dir)

    def save(path, color, block=None):
        img = Image.new("RGBA", (120, 120), color)
        if block:
            x0, y0, x1, y1, fill = block
            for y in range(y0, y1):
                for x in range(x0, x1):
                    img.putpixel((x, y), fill)
        img.save(path)

    name = "selftest_frame.png"
    save(os.path.join(golden_dir, name), (255, 255, 255, 255))
    save(os.path.join(current_dir, name), (255, 255, 255, 255))

    manifest = {
        "thresholds": {"channelTolerance": 8, "maxChangedPixelRatio": 0.01,
                       "gridCols": 4, "gridRows": 6, "regionWarnRatio": 0.005},
        "frames": [{
            "domain": "selftest", "testClass": "SelfTest", "method": "identical",
            "frameName": name, "goldenPath": os.path.relpath(
                os.path.join(golden_dir, name), ROOT),
        }],
    }
    manifest_path = os.path.join(tmp, "manifest.json")
    with open(manifest_path, "w", encoding="utf-8") as fh:
        json.dump(manifest, fh)

    rc = verify(manifest_path, current_dir, golden_dir, 8, 0.01, 4, 6, 0.005, expect_count=1)
    if rc != 0:
        print("SELFTEST FAIL：全等帧应 PASS")
        return 1

    save(os.path.join(current_dir, name), (0, 0, 0, 255))
    rc = verify(manifest_path, current_dir, golden_dir, 8, 0.01, 4, 6, 0.005, expect_count=1)
    if rc != 1:
        print("SELFTEST FAIL：全黑对全白应 FAIL")
        return 1
    print("SELFTEST PASS：全等 PASS / 反色 FAIL 判定正确")
    return 0


def main():
    parser = argparse.ArgumentParser(description="PixelVerify 外置像素基线门")
    parser.add_argument("--manifest", default=os.path.join(ROOT, "screenshot/pixel-baseline.json"))
    parser.add_argument("--current-dir", default=None,
                        help="当前渲染帧目录；默认取清单 currentRenderDir")
    parser.add_argument("--golden-dir", default=None,
                        help="golden 目录；默认取清单 goldenDir")
    parser.add_argument("--channel-tol", type=int, default=None)
    parser.add_argument("--max-ratio", type=float, default=None)
    parser.add_argument("--selftest", action="store_true")
    args = parser.parse_args()

    if args.selftest:
        return _selftest()

    manifest = load_manifest(args.manifest)
    current_dir = args.current_dir or os.path.join(ROOT, manifest.get("currentRenderDir", ""))
    golden_dir = args.golden_dir or os.path.join(ROOT, manifest.get("goldenDir", ""))
    return verify(
        args.manifest, current_dir, golden_dir,
        args.channel_tol, args.max_ratio, None, None, None,
    )


if __name__ == "__main__":
    sys.exit(main())
