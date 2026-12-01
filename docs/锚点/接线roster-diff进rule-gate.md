# 锚点卡 · 接线 roster-diff 进 rule-gate（Q-864 反向差集闸主线登记 g86）

> 用途：本棒接线单开工与回源依据。承接 `docs/修复-Q-864-反向差集闸.md` §7 交接末条「接线建议（主控动作，本单不做）」与 `docs/锚点/Q-864-反向差集闸.md` 三、口径「接线留待主控」。
> 文件域：`data_scripts/rule-gate.sh`、`data_scripts/gate-levels.json`、本卡与 `docs/修复-接线roster-diff进rule-gate.md`；不改闸脚本判据，不碰其它门禁编号。
> 红线：禁 git 写操作；禁本地编译（仅 `py_compile` / `bash -n`）；audit 定级不升 blocking；编号归属不确定时不许乱插。

## 一、逐字引文（文件:行，仓根相对全路径）

- `data_scripts/rule-gate.sh:380`：`pool_reg g86 "在册反向差集" "python3 data_scripts/check-agent-roster-diff.py"`；只读并行池预登记，命令串与执行块逐字一致，不自创参数。
- `data_scripts/rule-gate.sh:1397`：`# 86 在册↔活跃反向差集（Q-864，2026-12-01 接线；脚本本体 data_scripts/check-agent-roster-diff.py）。`；执行块注释首行，编号 86 与脚本名回源点。
- `data_scripts/rule-gate.sh:1404`：`if gate_active g86; then`；分级/档位过滤守卫，与既有闸同一 `gate_active` 口径。
- `data_scripts/rule-gate.sh:1405`：`pool_reap g86; pool_read g86`；池内回收并读出 stdout/rc/纯执行毫秒，不变量：被回收的 gid 必须真起跑过，禁止读空默认值当 PASS。
- `data_scripts/rule-gate.sh:1408`：`if [ "$RC86" -eq 0 ]; then ok "86在册反向差集" "$(echo "$RD86" | grep -E 'ROSTER-DIFF: PASS|ROSTER-DIFF: SKIP' | head -1)"`；rc=0 同时接纳 PASS 与 SKIP 两种末行串。
- `data_scripts/rule-gate.sh:1409`：`else bad "86在册反向差集" "$(echo "$RD86" | grep -E 'FAIL|ROSTER-DIFF: FAIL' | head -4 | tr '\n' ' ')"; fi`；rc=1 登记失败清单，消息换行压成空格，续行不脱离闸号。
- `data_scripts/rule-gate.sh:1410`：`tick_end g86 "在册反向差集" "$PG_RC" "$PG_MS"`；耗时与退出码进机读表 `/tmp/.gate_timing.tsv`。
- `data_scripts/gate-levels.json:1375`：`"id": "g86"`；`data_scripts/gate-levels.json:1376`：`"label": "86"`；`data_scripts/gate-levels.json:1378`：`"script": "check-agent-roster-diff.py"`。
- `data_scripts/gate-levels.json:1381`：`"level": "audit"`；`data_scripts/gate-levels.json:1391`：`"tier": "fast"`。
- `data_scripts/gate-levels.json:1383-1389`：`"compensation": { "channels": ["dispatch_realtime", "full_gate_round"], "note": "…" }`；两条渠道均在顶层 `compensation_channels` 在册，audit 无补偿不许降级。
- `data_scripts/check-agent-roster-diff.py:25`：`退出码：0 = PASS（或 SKIP 判不了）；1 = 差集内存在未登记且活跃的代理。`；执行块 rc 分流的脚本侧依据。
- `data_scripts/check-agent-roster-diff.py:230`：`print("ROSTER-DIFF: SKIP（无 agents 目录 %s，本环境无子代理轨迹，不判）"`；缺目录判 SKIP rc=0，不报噪声红。
- `data_scripts/check-agent-roster-diff.py:249`：`print("ROSTER-DIFF: FAIL（差集内未登记且活跃代理 %d 个：%s）"`；差集非空末行串。
- `data_scripts/check-agent-roster-diff.py:252`：`print("ROSTER-DIFF: PASS（近窗活跃 s_ 代理 %d 个全部在册；监察位/主控已排除）"`；差集为空末行串。

## 二、机械判据（可被 grep / 实跑命中）

1. **接线存在性**：`grep -n "check-agent-roster-diff.py" data_scripts/rule-gate.sh` 至少命中池登记行与执行块命令行两条非注释行；54 接线闸 `check-gate-wiring.py` 不报 g86 为孤儿。
2. **档位登记一致性**：`gate-levels.json` 中 g86 的 `script` 字段与脚本文件名逐字相等；`level=audit`、`tier=fast`；`compensation.channels` 键全部在册；`--check-compensation` 校验 PASS。
3. **编号唯一**：label `86` / id `g86` 不与既有 g01~g85 重号；JSON gates 总数 86。
4. **自测不欠账**：`python3 data_scripts/check-agent-roster-diff.py --selftest` 末行 `ROSTER-DIFF-SELFTEST: PASS`；g86 不进 selftest 欠账基线。
5. **实跑出结论**：默认全量 `bash data_scripts/rule-gate.sh` 输出含 `86在册反向差集` 行；rc=0 走 ok，rc=1 走 bad 并列差集 id；SKIP 不误记失败。

## 三、口径与边界（不许改）

- **定级理由**：活工作区兄弟代理、刚收口未出 30 分钟窗的代理属调度运行态抖动，与 ㊹/79 同口径；audit 不挡代码 push，`--blocking-only` 跳过；补偿走调度实时对账与全量 gate 收口复跑。
- **保守方向**：台账状态识别不出不猜成在飞；宁可漏注册被本闸点名，也不假绿。
- **不重复造判据**：tools=0 空轨迹归 ㉗ 跑题守卫；在册→轨迹存活归 79/㉗；本闸只管反向差集。
- **只读边界**：门禁调用不带 `--selftest`；脚本主流程不写 docs、不碰 git；入并行池的前提是单条只读命令。
- **未决边界**：执行代理自身是否需豁免、台账旧行状态词标准化，见修复报告 §7 交接，本卡不锁结论。
