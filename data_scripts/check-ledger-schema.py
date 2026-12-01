#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""写码期台账格式闸（A 段临时整改配套）。

为什么要有它：台账在 A 段已经变成「验收卡的唯一数据源」而不是给人读的报告——commit 错一位，
卡就整张消失；文件清单缺一项，B 段就找不到那份代码；@Test 自报虚高，判据就成了假下限。
2026-12-01 实测前述三类错误各发生过，故把格式从「约定」升级为「闸」。

七列固定形（顺序即下表，写错顺序按列数不合规处理）：
  单号单名 | commit | 净增行(+N) | @Test 数 | 机检(PASS/UNRUN) | 未验证项(≤40字) | 文件清单(、分隔)

合规与留档分开算：八列/六列等历史行只登记为「历史」不合格项，不判失败（旧行在 B 段按批清）；
新行（带文件清单列）不合规即 FAIL。
末行：LEDGER: PASS（合规 N / 历史 M）或 LEDGER: FAIL（原因）。
用法：python3 data_scripts/check-ledger-schema.py
"""
import os
import re
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LEDGER = os.path.join(ROOT, "docs/台账-写码期质量债.md")


def main():
    if not os.path.exists(LEDGER):
        print("LEDGER: FAIL（台账文件不存在）")
        return 1
    good, hist, bad = 0, 0, []
    for i, line in enumerate(open(LEDGER, encoding="utf-8"), 1):
        if not line.startswith("|"):
            continue
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        if not cells or cells[0] in ("单号单名", "单名") or set(cells[0]) <= set("-: "):
            continue
        if len(cells) < 4:
            hist += 1
            continue
        flist = [x for x in cells[6].split("、") if x.strip().endswith((".kt", ".md"))] if len(cells) > 6 else []
        if len(flist) < 2:
            hist += 1  # 无文件清单列 = 整改前历史行
            continue
        # 以下为合规行，逐项硬核
        if len(cells) != 7:
            bad.append("第%d行 列数 %d≠7" % (i, len(cells)))
            continue
        commit = cells[1]
        if subprocess.run(["git", "cat-file", "-e", commit + "^{commit}"], cwd=ROOT,
                          capture_output=True).returncode != 0:
            bad.append("第%d行 commit %s 不可达" % (i, commit))
            continue
        miss = [f for f in flist if not os.path.exists(os.path.join(ROOT, f))]
        if miss:
            bad.append("第%d行 文件不存在：%s" % (i, miss[0]))
            continue
        real = 0
        for f in flist:
            if "/src/test/" in f:
                real += open(os.path.join(ROOT, f), encoding="utf-8").read().count("@Test")
        m = re.search(r"\d+", cells[3])
        if not m or int(m.group()) != real:
            bad.append("第%d行 @Test 记 %s 实测 %d" % (i, cells[3], real))
            continue
        if cells[4] not in ("PASS", "UNRUN"):
            bad.append("第%d行 机检列应只写 PASS/UNRUN，实为「%s」" % (i, cells[4][:16]))
            continue
        if len(cells[5]) > 40:
            bad.append("第%d行 未验证项 %d 字 > 40" % (i, len(cells[5])))
            continue
        good += 1

    if bad:
        print("LEDGER: FAIL（%d 处：%s）" % (len(bad), "；".join(bad[:3])))
        return 1
    print("LEDGER: PASS（合规 %d / 历史 %d）" % (good, hist))
    return 0


if __name__ == "__main__":
    sys.exit(main())
