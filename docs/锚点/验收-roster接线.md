# 锚点卡 · 验收 roster-diff 反向差集闸接线（Q-864 / g86）

> 用途：本验收单开工与回源依据。承接 `docs/锚点/接线roster-diff进rule-gate.md`（写码方接线卡）与 `docs/验收-复核-roster接线.md`。本卡只列可被 grep / 实跑命中的机械锚点，不录二手结论。
> 边界：只读验收；未改闸脚本判据、未改 app/src、未碰台账队列；未做 git 写与本地编译。

## 一、接线落点锚点（文件:行，逐字）

- `data_scripts/rule-gate.sh:380`：`pool_reg g86 "在册反向差集" "python3 data_scripts/check-agent-roster-diff.py"`；只读并行池预登记。
- `data_scripts/rule-gate.sh:1404`：`if gate_active g86; then`；分级 / 档位过滤守卫。
- `data_scripts/rule-gate.sh:1405`：`pool_reap g86; pool_read g86`；回收池内结果，读出 stdout / rc / 毫秒。
- `data_scripts/rule-gate.sh:1408`：`if [ "$RC86" -eq 0 ]; then ok "86在册反向差集" "$(echo "$RD86" | grep -E 'ROSTER-DIFF: PASS|ROSTER-DIFF: SKIP' | head -1)"`；rc=0 接纳 PASS / SKIP。
- `data_scripts/rule-gate.sh:1409`：`else bad "86在册反向差集" "$(echo "$RD86" | grep -E 'FAIL|ROSTER-DIFF: FAIL' | head -4 | tr '\n' ' ')"; fi`；rc 非 0 登记失败清单。
- `data_scripts/rule-gate.sh:1410`：`tick_end g86 "在册反向差集" "$PG_RC" "$PG_MS"`；耗时与退出码进机读表。
- `data_scripts/rule-gate.sh:1411`：`else skip_audit "86在册反向差集"; fi`；守卫假分支走 skip_audit。
- `data_scripts/gate-levels.json:1375` `"id": "g86"`；`:1376` `"label": "86"`；`:1378` `"script": "check-agent-roster-diff.py"`；`:1381` `"level": "audit"`；`:1391` `"tier": "fast"`；`:1385-1386` 渠道 `dispatch_realtime` / `full_gate_round`。
- `data_scripts/rule-gate.sh:183`：`gate_active` 阻塞档过滤——`BLOCKING_ONLY=1` 且 `level=audit` 返回假。

## 二、闸脚本口径锚点（文件:行）

- `data_scripts/check-agent-roster-diff.py:46`：`SUPERVISOR_ID = "s_000vs16A0h6"`；常驻监察位。
- `data_scripts/check-agent-roster-diff.py:211-213`：监察位豁免并计数，不进 fail。
- `data_scripts/check-agent-roster-diff.py:25`：退出码 0 = PASS / SKIP 判不了；1 = 差集内存在未登记且活跃代理。
- `data_scripts/check-agent-roster-diff.py:230`：缺 agents 目录判 SKIP rc=0。
- `data_scripts/check-agent-roster-diff.py:249`：差集非空末行 `ROSTER-DIFF: FAIL（…）`；`:252` 差集为空末行 `ROSTER-DIFF: PASS（…）`。

## 三、实跑回源锚点（命令 + 末行原文）

- selftest：`python3 data_scripts/check-agent-roster-diff.py --selftest` → 末行 `ROSTER-DIFF-SELFTEST: PASS`，rc=0（15 夹具全 OK）。
- 独立实跑首轮：`python3 data_scripts/check-agent-roster-diff.py` → 末行 `ROSTER-DIFF: FAIL（差集内未登记且活跃代理 7 个：s_000vA4qj1aK, s_000vAVk2pc3, s_000vYF3u4ST, s_000vYLgoMcT, s_000vYLgogWK, s_000vltuOHfb, s_000vltum1Lg）`，rc=1；头部 `active_s=8 registered=5 excluded_supervisor=1`。
- 复跑：末行 `ROSTER-DIFF: FAIL（差集内未登记且活跃代理 3 个：s_000vltuOHfb, s_000vltuQFhF, s_000vltubBqF）`，rc=1；头部 `active_s=8 registered=10 excluded_supervisor=0`。
- 阻塞档：`bash data_scripts/rule-gate.sh --blocking-only` → g86 行 `86在册反向差集  SKIP(audit：--blocking-only 跳过…)`；末行 `GATE: FAIL —— 失败步骤清单（5 项；全量（blocking-only：audit 项已跳过…））`；清单不含 g86。
- 全量档：`bash data_scripts/rule-gate.sh` → g86 行 `86在册反向差集  FAIL … ROSTER-DIFF: FAIL（差集内未登记且活跃代理 3 个：…）`；耗时 `g86 2.12s rc=1`；末行 `GATE: FAIL —— 失败步骤清单（24 项；全量）`。
- 配套闸：`bash data_scripts/rule-gate.sh --check-compensation` → `GATE-COMPENSATION: PASS（audit 59 条渠道全部在册，blocking 27 条补偿为 null，渠道字典 8 个）`。
- 配套闸：`python3 data_scripts/check-gate-wiring.py` → `GATE-WIRING: PASS（90 个门禁均接线；历史孤儿基线 0 个）`。
- 收口自检：`python3 data_scripts/check-onboarding.py` → `ONBOARD: PASS（12 份报告；样板已接通四份必读）`；`python3 data_scripts/check-count-drift.py` → `COUNT-DRIFT: PASS`。

## 四、验收判定锚点

- 编号唯一：全表 total 86，重复 id 为空；g86 / `86` 不撞 g01~g85、①~㊿、51~85；既有 label `④` 重号为 HEAD 基线存量（g04 / g05），非本单引入。
- 成对接线：池登记 ↔ 守卫 / reap-read / rc 分支 / tick_end / skip_audit 五项成对齐全。
- 分级成立：blocking-only 下 g86 跳过且不进阻断清单；全量下真执行真出 FAIL；未发现实际阻断，未发现永久跳过。
- 差集定性：三轮点名对象均为活工作区在跑的写码 / 验收 / 体检兄弟代理或执行代理自身；僵尸死单 0；监察位已排除。
- 结论：有条件通过。条件① 差集口径收窄（self 豁免 / 宽限窗 / 超窗点名）交调度层 / 闸 owner 待裁；条件② 既有 ④ 重号交编号治理 owner 核对。
