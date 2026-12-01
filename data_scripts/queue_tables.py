#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""队列表格块扫描单源（Q-876：第三表脱出解析域修复）。

为什么抽公共模块：㊶ 队列台账闸（check-queue-ledger.py）、交接快照闸
（update-handover.py）、代理名册差集闸（check-agent-roster-diff.py）三处曾各写一套
markdown 表解析，且都踩在「遇二级标题即停」的同一布局根因上——文档里第二张/第三张
同构表整段脱出解析范围，单子静默丢对账（比报红更危险：报红有人看见，丢单没人知道）。
表格块识别口径只此一份，三处消费方同源，避免下一轮一边修了一边又漂移。

解析口径（本模块 docstring 与代码逐条对应，改动口径必须三处一起过）：
  1. 二级标题（`## ...`）不终止解析：标题只是文档分段，不是表格边界。旧实现遇 `##`
     即 break / 进历史 latch，导致标题之后的同构续段整段不可见。
  2. 参考表头 = 文件内第一张含「标题」「状态」字样的表头行；后续每张表逐格文本与
     列数都和参考表头一致 → 同构表，数据行进集合；列数不同或表头不同 → 整张异构表
     SKIP，记录行号/表头/列数，不许静默丢（消费方负责把 SKIP 记录打印出来）。
  3. 分隔线（`---`）跳过；非竖线行跳过。
  4. 续段回归：异构块之后再次出现与参考表同列数、首列 `Q-xx` 的行，视为主表续段
     重新纳入解析（真实队列历史留档段之后无重复表头、6 列续段直接续到 EOF；
     Q-864-L1 夹具回归口径与此一致）。
"""
import re

# 首列派单号：Q- 加数字（队列/台账行首列身份锚点）。
QID_RE = re.compile(r"Q-\d+")
# 表头行识别标记：同时含「标题」「状态」字样才认定为派单表表头。
HEADER_MARKERS = ("标题", "状态")


def split_row(line: str) -> list[str]:
    """剥首尾竖线并按竖线切格，逐格去空白。"""
    return [c.strip() for c in line.strip().strip("|").split("|")]


def is_separator(cells: list[str]) -> bool:
    """markdown 表头分隔线：整格只由 `-` `:` 空白构成。"""
    return bool(cells) and set("".join(cells)) <= set("-: ")


def is_header(cells: list[str]) -> bool:
    """表头行：同时含标题列与状态列标记。"""
    return any("标题" in c for c in cells) and any("状态" in c for c in cells)


def scan_tables(path: str) -> dict:
    """扫描队列文件全部表格块，返回同构行 / 异构跳过记录 / 结构候选行。

    返回 dict：
      header: list[str] | None  参考表头单元格（第一张派单表表头）；
      rows: list[dict]  同构表数据行，每行
        {id, title, created, status, dep, domain, ncols, line, cells}；
      skipped: list[dict]  异构表跳过记录 {line, header, ncols, reason}；
      structural: list[dict]  结构候选行（列数==参考列数且首列 Q-xx），
        供「解析行数 ↔ 文件结构行数」对账守卫使用。

    文件不存在时返回空结果（消费方按无队列对象处理，不抛异常中断）。
    """
    rows: list[dict] = []
    skipped: list[dict] = []
    structural: list[dict] = []
    reference: list[str] | None = None
    active = True  # 当前块是否与参考表同构；异构表头出现后置 False

    try:
        fh = open(path, encoding="utf-8", errors="ignore")
    except FileNotFoundError:
        return {"header": None, "rows": [], "skipped": [], "structural": []}

    with fh:
        for lineno, line in enumerate(fh.read().splitlines(), 1):
            # 口径 1：二级标题不终止解析（旧根因：遇 ## break 漏第三表）。
            if line.startswith("##"):
                continue
            if not line.startswith("|"):
                continue
            cells = split_row(line)
            if is_separator(cells):
                continue

            if is_header(cells):
                if reference is None:
                    reference = cells
                    active = True
                elif cells == reference:
                    active = True
                else:
                    # 口径 2：表头/列数不一致 → 整表 SKIP，记录位置不静默丢。
                    active = False
                    skipped.append({
                        "line": lineno,
                        "header": cells,
                        "ncols": len(cells),
                        "reason": "表头与参考表不一致，整表 SKIP（不混入同构集合）",
                    })
                continue

            if reference is not None:
                if QID_RE.match(cells[0] or "") and len(cells) == len(reference):
                    structural.append({"line": lineno, "id": cells[0], "ncols": len(cells)})
                    # 口径 4：同构列数续段回归，重新纳入解析。
                    if not active:
                        active = True
                if active:
                    rows.append({
                        "id": cells[0],
                        "title": cells[1] if len(cells) > 1 else "",
                        "created": cells[2] if len(cells) > 2 else "",
                        "status": cells[3] if len(cells) > 3 else "",
                        "dep": cells[4] if len(cells) > 4 else "",
                        "domain": cells[5] if len(cells) > 5 else "",
                        "ncols": len(cells),
                        "line": lineno,
                        "cells": cells,
                    })
                else:
                    # 异构表块内的数据行：不计入同构集合，逐行留痕（位置可回源）。
                    skipped.append({
                        "line": lineno,
                        "id": cells[0],
                        "ncols": len(cells),
                        "reason": "异构表块内数据行，不混入同构集合",
                    })

    return {"header": reference, "rows": rows,
            "skipped": skipped, "structural": structural}
