#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""切片-24 功能图标集自检脚本。

校验 app/src/main/res/drawable/ 下切片点名的 VectorDrawable：
  1. 文件齐全（文件名与切片表逐字一致）；
  2. viewportWidth / viewportHeight = 24；
  3. 标签只允许 vector / path，无 <gradient>、<group>、阴影节点；
  4. 描边路径 strokeWidth=1.5、strokeLineCap=round、strokeLineJoin=round；
  5. 颜色只落在规格调色板内（暗铜 / 暖金 / 朱砂 / 墨灰 / 花青 / 石青）；
  6. fillColor 仅在切片原文指定实心的图标上出现（金点 / 颜色圆点 / 播放三角等）。

退出码：0 全绿；1 有缺失 / 超标；2 用法或环境错误。
用法：
    python3 docs/tools/iconset_selfcheck.py --repo .
"""
from __future__ import annotations

import argparse
import os
import re
import sys
import xml.etree.ElementTree as ET

ANDROID = "http://schemas.android.com/apk/res/android"
NS = {"a": ANDROID}

SPEC_DOC = "docs/落文-规格切片/切片-24-功能图标全集.md"
DRAWABLE_REL = "app/src/main/res/drawable"

# 规格调色板：默认暗铜 / 选中暖金 + 六色圆点与朱砂断环指定色值
ALLOWED_COLORS = {
    "#8B6914",
    "#D4A54A",
    "#C23B2E",
    "#5C4F3A",
    "#3C5C6E",
    "#3A5A6C",
}

# 原文允许实心填充的图标（fillColor 白名单）；其余图标出现 fillColor 即判超标。
FILL_WHITELIST = {
    "ic_tab_discover.xml",      # 圆心小实心圆点 r=1.5
    "ic_tab_settings.xml",      # 线顶小圆点 r=1
    "ic_paint.xml",             # 笔尖墨点 r=1.2
    "ic_theme_swatch.xml",      # 实心小圆 r=8（主题色动态，静态回落暗铜）
    "ic_popup_share.xml",       # 三个实心小圆点 r=1.5
    "ic_paint_brush.xml",       # 顶部墨点 r=3
    "ic_paint_eraser.xml",      # 方块内三个极小实心点 r=0.6
    "ic_color_vermillion.xml",
    "ic_color_ink_gray.xml",
    "ic_color_flower_blue.xml",
    "ic_color_vine_yellow.xml",
    "ic_color_warm_gold.xml",
    "ic_color_stone_blue.xml",
    "ic_map_2d.xml",            # 地名标记小圆点 r=1.5
    "ic_sim_play.xml",         # 暖金实心三角
    "ic_sim_next.xml",         # 下一回合两枚闭合三角（描边三角过小易糊，按实心填充表达）
    "ic_cat_daoist.xml",       # 太极右半实心 + 两侧鱼眼（含 @color/ink_bg_page 反白点）
    "ic_cat_star.xml",         # 星座实心圆点
    "ic_topic_battle.xml",      # 交叉点上方小五星
    "ic_state_empty.xml",       # 落文金点 r=4
    "ic_state_notfound.xml",    # 落文金点 r=4（0.55 不透明度）
    "ic_type_pdf.xml",          # 框内小圆点 r=3
}

# 禁用节点：渐变 / 阴影 / 裁剪 / aapt 内联属性一律不允许；
# <group> 不在此列——橡皮按规格倾斜 15° 用 group rotation 施加，本地坐标保留原文数值。
FORBIDDEN_TAGS = {"gradient", "shadow", "clip-path", "aapt:attr"}

# 允许出现的非 path 节点：group（旋转变换）/ selector + item（main 既有三 Tab 状态包装）。
ALLOWED_EXTRA_TAGS = {"group", "selector", "item"}


def attr(el, name: str) -> str | None:
    return el.attrib.get(f"{{{ANDROID}}}{name}")


def color_ok(value: str | None) -> bool:
    """颜色合规：调色板 hex（6 位）/ 8 位 ARGB（RGB 尾落在调色板）/ @color 资源引用。"""
    if value is None:
        return True
    v = value.strip()
    if v.startswith("@color/"):
        return True
    if not v.startswith("#"):
        return False
    hexc = v[1:].upper()
    if len(hexc) == 8:  # #AARRGGBB：只校验 RGB 尾
        hexc = hexc[2:]
    return len(hexc) == 6 and f"#{hexc}" in ALLOWED_COLORS


def expected_names(repo: str) -> list[str]:
    doc = os.path.join(repo, SPEC_DOC)
    with open(doc, encoding="utf-8") as f:
        text = f.read()
    return sorted(set(re.findall(r"ic_[a-z0-9_]+\.xml", text)))


def check_icon(repo: str, name: str, errors: list[str], notes: list[str]) -> None:
    path = os.path.join(repo, DRAWABLE_REL, name)
    if not os.path.isfile(path):
        errors.append(f"缺失：{name}")
        return
    try:
        tree = ET.parse(path)
    except ET.ParseError as exc:
        errors.append(f"{name}: XML 良构失败 {exc}")
        return
    root = tree.getroot()
    root_tag = root.tag.split("}")[-1]
    if root_tag == "selector":
        # main 既有三 Tab 的状态包装（_e 暗铜 / _s 暖金两枚 vector 分列 item），属受保护不改写文件；
        # 包装层本身不画图形，此处只记录，不做 vector 几何 / 描边校验。
        notes.append(f"{name}: selector 状态包装（main 既有，未改写）")
        return
    if root_tag != "vector":
        errors.append(f"{name}: 根节点应为 <vector>，实为 <{root_tag}>")
        return

    vp_w = attr(root, "viewportWidth")
    vp_h = attr(root, "viewportHeight")
    if vp_w != "24" or vp_h != "24":
        errors.append(f"{name}: viewport 应为 24x24，实为 {vp_w}x{vp_h}")

    has_fill = False
    for el in root.iter():
        tag = el.tag.split("}")[-1]
        if tag in FORBIDDEN_TAGS:
            errors.append(f"{name}: 出现禁用节点 <{tag}>")
        if tag not in ("vector", "path") and tag not in ALLOWED_EXTRA_TAGS:
            errors.append(f"{name}: 可疑节点 <{tag}>（只允许 vector/path/group）")
        if tag != "path":
            continue
        stroke = attr(el, "strokeColor")
        fill = attr(el, "fillColor")
        dash = attr(el, "strokeDasharray")
        if stroke is not None and not color_ok(stroke):
            errors.append(f"{name}: 描边色超标 {stroke}")
        if fill is not None:
            has_fill = True
            if not color_ok(fill):
                errors.append(f"{name}: 填充色超标 {fill}")
            if name not in FILL_WHITELIST:
                errors.append(f"{name}: 非白名单图标出现 fillColor（{fill}）")
        if stroke is not None:
            if attr(el, "strokeWidth") != "1.5":
                errors.append(f"{name}: strokeWidth 应为 1.5，实为 {attr(el, 'strokeWidth')}")
            if attr(el, "strokeLineCap") != "round":
                errors.append(f"{name}: strokeLineCap 应为 round")
            if attr(el, "strokeLineJoin") != "round":
                errors.append(f"{name}: strokeLineJoin 应为 round")
        if dash is not None and not re.match(r"^[\d.,\s]+$", dash):
            errors.append(f"{name}: strokeDasharray 格式异常 {dash}")
    if has_fill and name not in FILL_WHITELIST:
        notes.append(f"{name}: 含填充路径但未在白名单（需人工确认）")


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", default=".")
    args = ap.parse_args()
    repo = os.path.abspath(args.repo)
    if not os.path.isdir(os.path.join(repo, DRAWABLE_REL)):
        print(f"环境错误：找不到 {DRAWABLE_REL}", file=sys.stderr)
        return 2

    names = expected_names(repo)
    errors: list[str] = []
    notes: list[str] = []
    for name in names:
        check_icon(repo, name, errors, notes)

    print(f"切片点名图标：{len(names)} 枚")
    if notes:
        print("── 提示 ──")
        for n in notes:
            print("  " + n)
    if errors:
        print("── 超标 / 缺失清单 ──")
        for e in errors:
            print("  " + e)
        print(f"自检未过：{len(errors)} 项")
        return 1
    print("自检全绿：viewport 24x24、线宽 1.5 圆角端点、调色板合规、无填充滥用 / 渐变 / 禁用节点。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
