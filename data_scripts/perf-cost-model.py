#!/usr/bin/env python3
"""帧预算账本复算器（N-001 的复算凭据）。

为什么要有这个脚本：账本里的每个数字都是"常量 → 算式"的结果。文档里写死数字会腐烂，
脚本每次从源码常量重算一遍，与文档逐数对照即可发现"常量改了、账没跟"。
只读精确路径（不递归、不全仓扫描），一个进程跑完，沙箱 load 友好。

用法：python3 data_scripts/perf-cost-model.py
退出码：0 正常；2 源码常量提取失败（说明常量被改名，账本必须同步改）
"""
import math
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PARAMS = ROOT / "app/src/main/java/io/legado/app/ui/components/VerticalReaderParams.kt"
TOKENS = ROOT / "app/src/main/java/io/legado/app/ui/book/read/ink/InkTokens.kt"
PAGE_VIEW = ROOT / "app/src/main/java/io/legado/app/ui/book/read/ink/VerticalPageView.kt"

REF_W, REF_H, DENSITY = 1080, 2400, 3.0


def grab(path: Path, name: str) -> float:
    """从 Kotlin 源码里取 `const val NAME ... = <数值>` 或 `val NAME: T = <数值>` 的数值。"""
    if not path.exists():
        sys.exit(f"缺文件：{path}")
    text = path.read_text(encoding="utf-8", errors="replace")
    m = re.search(rf"\b{name}\b[^=\n]*=\s*([0-9]+(?:\.[0-9]+)?)f?", text)
    if not m:
        sys.exit(f"[FAIL] {path.name} 里取不到常量 {name}（可能改名，账本需同步）")
    return float(m.group(1))


def main() -> int:
    col_ratio = grab(PARAMS, "COLUMN_WIDTH_RATIO")
    body_sp = grab(PARAMS, "BODY_FONT_SIZE_SP")
    line_ratio = grab(PARAMS, "LINE_HEIGHT_RATIO")
    col_gap_ratio = grab(PARAMS, "COLUMN_GAP_RATIO")
    particles = int(grab(TOKENS, "PARTICLE_COUNT"))
    particles_low = int(grab(TOKENS, "PARTICLE_COUNT_LOW_SPEC"))
    flecks = int(grab(TOKENS, "BURST_FLECK_COUNT"))
    # 颗粒贴片边长写在 rebuildNoiseTile 里的 48f.dpToPx()，取该字面量
    tile_dp = grab(PAGE_VIEW, "tilePx")

    body_px = body_sp * DENSITY
    text_block = REF_W * col_ratio
    note_band = REF_W - text_block
    col_gap = body_px * col_gap_ratio
    slot = body_px + col_gap
    columns = max(1, int((text_block + col_gap) / slot))
    pitch = body_px * line_ratio
    content_h = REF_H - body_px * 2
    rows = max(0, int(content_h / pitch))
    cells = columns * rows

    tile_px = tile_dp * DENSITY
    tile_cols = math.ceil(REF_W / tile_px)
    tile_rows = math.ceil(REF_H / tile_px)
    tiles = tile_cols * tile_rows

    draws = 1 + 2 + tiles + particles + cells + 2 + 0 + 1 + 1
    draws_burst = draws + 1 + flecks
    envelope_us = 16000.0 / draws
    allocations = 3 + cells * 2

    print("== 参考屏 1080x2400 @3x, 正文 %.0fsp ==" % body_sp)
    print(f"正文字号 px        = {body_px:.1f}")
    print(f"版心宽 / 注音栏 px  = {text_block:.1f} / {note_band:.1f}")
    print(f"列厚 / 列间距 / 槽  = {body_px:.1f} / {col_gap:.1f} / {slot:.1f}")
    print(f"列数               = {columns}")
    print(f"字距 / 版心高       = {pitch:.1f} / {content_h:.1f}")
    print(f"每列字数 / 一页字数 = {rows} / {cells}")
    print(f"贴片 px / 铺法      = {tile_px:.0f} / {tile_cols}x{tile_rows} = {tiles} 次")
    print("-- 一帧 draw 调用 --")
    print(f"底色 1 + 渐变 2 + 贴图 {tiles} + 粒子 {particles} + 正文 {cells} + 进度线 2 + 掀角 2 = {draws}")
    print(f"墨爆态（+1 圈 +{flecks} 屑）      = {draws_burst}")
    print(f"均摊可容许（16ms/{draws}）      = {envelope_us:.1f} us/op")
    print(f"每帧对象分配（3 + {cells}x2）    = {allocations} 个")
    print(f"低端机粒子数                     = {particles_low}")
    return 0


def crossing() -> None:
    """战役回放：地形 32×32 是大头。部队/渡口数从场景 JSON 实读，不猜 Campaign.sectors（该字段不存在）。"""
    import json

    ctrl = ROOT / "app/src/main/java/io/legado/app/ui/map/crossing/engine/CampaignController.kt"
    grid_n = int(grab(ctrl, "GRID_N"))
    data_path = ROOT / "app/src/main/assets/topics/cpc/chishui_phases.json"
    if not data_path.exists():
        sys.exit(f"缺文件：{data_path}")
    d = json.loads(data_path.read_text(encoding="utf-8"))
    phases = d.get("phases") or []
    corps = max((len(p.get("armies") or []) for p in phases), default=0)
    fords = max((len(p.get("crossings") or []) for p in phases), default=0)
    null_strength = sum(
        1 for p in phases for a in (p.get("armies") or []) if a.get("strength") is None
    )

    terrain = grid_n * grid_n
    lower = 1 + terrain + fords + fords + corps * 3
    envelope = 16000.0 / lower

    print()
    print("== 战役回放（四渡赤水场景，实读 JSON） ==")
    print(f"相数 / 部队上限 / 渡口上限 = {len(phases)} / {corps} / {fords}")
    print(f"兵力 null 的部队数         = {null_strength}（文献未载，UI 不许用 0 顶替）")
    print(f"地形格数                   = {grid_n}x{grid_n} = {terrain}")
    print(f"下限图元（河道/路线记 0）  = 1 + {terrain} + {fords} + {fords} + {corps}x3 = {lower}")
    print(f"均摊可容许（16ms/{lower}）  = {envelope:.1f} us/op")
    print(f"地形占整屏比例             = {terrain / lower:.1%}")
    print("注：河道格数与路线段数属数据侧未取，账本给的是下限；取到后按 +N 线性加。")


if __name__ == "__main__":
    rc = main()
    if rc == 0:
        crossing()
    raise SystemExit(rc)
