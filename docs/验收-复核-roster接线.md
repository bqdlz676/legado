锚点卡：docs/锚点/验收-roster接线.md

# 验收-复核 · roster-diff 反向差集闸接线进 rule-gate（Q-864 / g86）

> 独立验收单，只读：未改任何脚本/代码/文档（本报告与对应锚点卡除外），未做任何 git add/commit/push/revert/checkout，未跑 gradle/gradlew/javac/kotlinc。验收方不复用写码代理，写码方自评一律不采信，计数与末行均由本验收方自己重算、自己实跑取数。

## 守则回执

- 指纹：docs/机制-总控必读.md=2de970a10807；docs/机制-子代理必读.md=bb14d074664d；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43
- 逐字引用 1：「**不采信写码方的自评**：它说"已验证"不算证据；它给的计数要你自己重算。」（docs/机制-验收代理必读.md:10）
- 逐字引用 2：「**不复用写码代理**：如果发现写码方与验收方是同一上下文/同一代理，直接判定本次验收无效。」（docs/机制-验收代理必读.md:12）
- 逐字引用 3：「数量类结论必须给"命令 + 真实输出"，不许只给结论数字。」（docs/机制-验收代理必读.md:28）
- 适用条款：独立验收不复用写码代理；不采信写码方自评、计数自己重算；数量结论给命令 + 真实末行；本单只判不改，未改闸脚本判据、未改 app/src、未碰台账队列、未做 git 写与本地编译。
- 监察复核：请监察复核本单 g86 roster-diff 接线｜产物 docs/验收-复核-roster接线.md + docs/锚点/验收-roster接线.md｜遗留 差集口径收窄方案待裁（见 §8 问题 1）（监察复核＝第十大机制观测，不等于 L1/L2 独立验收通过）。

## 1. 验收对象与边界

- 仓库：`/home/user/Doubao/chats/38454122521460994/legado`；分支 `wip/q549-q553-20261129`；HEAD `c1eb4a91853b16160dba2026d48eba9ffeba285b`。
- 被验产物：
  - 写码报告 `docs/修复-接线roster-diff进rule-gate.md`（自评不采信，仅作待验主张清单）；
  - 锚点卡 `docs/锚点/接线roster-diff进rule-gate.md`；
  - 被改文件 `data_scripts/rule-gate.sh`（:380 池登记、:1397-1411 执行块）、`data_scripts/gate-levels.json`（:1375-1392 g86 登记）；
  - 闸脚本本体 `data_scripts/check-agent-roster-diff.py`（本单未改判据，仅回源核对口径）。
- 验收口径：本闸风险不是「没接上」，而是「接上了但被永久跳过」或「靠定 audit 变相放行」；另需判断差集恒红是否为可接受的活工作区抖动口径。

## 2. 总结论

**有条件通过。**

- 接线本体验收项全部通过，本单接线无需返工：编号唯一、池登记与执行块成对、补偿渠道在册、selftest 双向 PASS、接线闸不报孤儿、补偿渠道校验 PASS、未越界改闸脚本判据。
- 条件（挂账跟进，不阻断本次接线收口）：
  1. 差集口径收窄方案交调度层 / 闸 owner 裁定（见 §8 问题 1），避免 g86 在活工作区每轮恒红、长期被无视。
  2. 既有 label ④ 重号交编号治理 owner 核对（见 §8 问题 2），非本单引入。

## 3. A · 编号唯一性（自查全表，不照抄写码方数字）

- 取数命令：`python3` 解析 `data_scripts/gate-levels.json` 全表，统计 id / label 重复。
- 实测：total 86；重复 id 为空；重复 label 仅 `④`；g86 的 label=`86`，全表仅此一处 `86`；分级计数 audit 59 / blocking 27。
- g86 条目实测字段：id=`g86`、label=`86`、name=`在册反向差集`、script=`check-agent-roster-diff.py`、nature=`bad`、scope=`live-queue`、level=`audit`、tier=`fast`（`data_scripts/gate-levels.json:1375-1391`）。
- 撞号核对：g86 / 86 不与既有 g01~g85、①~㊿、51~85 任何 id 或 label 冲突；id 序列末三位为 84、85、86，无插号、无重号。
- 既有存量重号：label `④` 同时挂在 g04 与 g05。回源 HEAD 基线 `git show HEAD:data_scripts/gate-levels.json`（total 85）即已存在该重号，属既有存量，非本单 g86 引入。归属与处置见 §8 问题 2。

## 4. B · 接线完整性（池登记 ↔ 执行块成对）

- 池登记行：`data_scripts/rule-gate.sh:380`
  `pool_reg g86 "在册反向差集" "python3 data_scripts/check-agent-roster-diff.py"`
- 执行块：`data_scripts/rule-gate.sh:1397-1411`
  - `:1404` `if gate_active g86; then` —— 分级 / 档位过滤守卫，与既有闸同一 `gate_active` 口径；
  - `:1405` `pool_reap g86; pool_read g86` —— 回收池内结果并读出 stdout / rc / 纯执行毫秒；
  - `:1408` rc=0 走 `ok`，消息串接纳 `ROSTER-DIFF: PASS|SKIP`；
  - `:1409` 非 0 走 `bad`，FAIL 行压成空格续行，续行不脱离闸号；
  - `:1410` `tick_end g86 "在册反向差集" "$PG_RC" "$PG_MS"` —— 耗时与退出码进机读表；
  - `:1411` 守卫为假走 `skip_audit "86在册反向差集"`。
- 成对性核对结论：有 pool_reg 即有守卫 ✓、有 pool_reap/pool_read ✓、有 rc 分支（ok/bad）✓、有 tick_end ✓、假分支 skip_audit ✓。无「只登记不执行」或「执行块无登记」的悬空闸。
- 改动面核对：`git diff data_scripts/rule-gate.sh` 仅新增池登记 1 行 + 注释 2 行 + 执行块；`git diff data_scripts/gate-levels.json` 仅日期 `updated` 由 `2026-11-30` 改 `2026-12-01` 并追加 g86 条目；两文件未触碰其它门禁编号与口径。
- 命令串一致性：池登记命令串与执行块回收的脚本文件名逐字一致，未自创参数。

## 5. C · 分级口径实测（核心：audit 是否真不阻断、是否被跳过）

### 5.1 机制依据

- `data_scripts/rule-gate.sh:181-187` `gate_active()`：`:183` `[ "$BLOCKING_ONLY" -eq 0 ] || [ "${GATE_LEVEL[$1]:-blocking}" != "audit" ] || return 1` —— `--blocking-only` 下 level=audit 的闸返回假（不激活）；未知 id fail-safe 归 blocking。`:185-186` 另做 `--fast` 档位过滤。
- g86 在 `gate-levels.json:1381` 登记 `level=audit`，`:1391` `tier=fast`。

### 5.2 `--blocking-only` 实跑（命令：`bash data_scripts/rule-gate.sh --blocking-only`，日志 `/tmp/gate_blocking.log`）

- g86 控制台行（日志 :330）：
  `86在册反向差集  SKIP(audit：--blocking-only 跳过，分级与补偿见 data_scripts/gate-levels.json)`
- 末行结论（日志 :400）：
  `GATE: FAIL —— 失败步骤清单（5 项；全量（blocking-only：audit 项已跳过，分级与补偿见 data_scripts/gate-levels.json））：`
- 5 项 ✗ 失败清单逐条核过，无任何一行含 `86` / `在册反向差集`；g86 未进 blocking 失败清单。
- 阻塞档运行目录 `/tmp/.gate_run_7616` 下无 `g86.out/.rc/.ms` 产物，证明本轮 g86 未被启动、未被回收（与 skip_audit 分支一致）。
- 计时表残留说明：`/tmp/.gate_timing.tsv` 出现 `g86 2321ms rc=1`，回源核对该数值来自并发的另一轮全量运行目录 `/tmp/.gate_run_10458`（其 `g86.ms=2321`、`g86.rc=1`），并非本次阻塞档产物；属并发共享临时文件残留，不影响 blocking 判定（见 §8 问题 3）。

### 5.3 默认全量实跑（命令：`bash data_scripts/rule-gate.sh`，日志 `/tmp/gate_full_verify.log`）

- g86 控制台行（日志 :394）：
  `86在册反向差集  FAIL  FAIL s_000vltuOHfb tools=108 … FAIL s_000vltuQFhF tools=86 … FAIL s_000vltubBqF tools=63 … ROSTER-DIFF: FAIL（差集内未登记且活跃代理 3 个：s_000vltuOHfb, s_000vltuQFhF, s_000vltubBqF）`
- 耗时表（日志 :438）：`g86  2.12s rc=1  在册反向差集`。
- 末行结论（日志 :484）：`GATE: FAIL —— 失败步骤清单（24 项；全量）：`；g86 列入全量清单（日志 :508）。全量清单本就包含 audit 项，与 blocking-only 过滤口径不冲突。

### 5.4 C 项判断

- audit 定级机械成立：`--blocking-only` 下 g86 确被跳过、不进 blocking 失败清单、不阻断 push；全量模式下 g86 真启动、真出 FAIL 结论，未被永久跳过。
- 未发现「g86 FAIL 实际阻断 push」，也未发现「g86 被静默跳过永不执行」。定级不是变相放行：FAIL 在全量清单可见、有补偿渠道，只是不进 blocking 阻断集。
- 需提示的口径风险（不属定级错误，属差集口径，见 §8 问题 1）：全量下 g86 当前恒为 FAIL，差集点名的多为活工作区兄弟代理与执行代理自身。

## 6. D · 实跑：selftest 与差集逐id归类

### 6.1 脚本双向自测

- 命令：`python3 data_scripts/check-agent-roster-diff.py --selftest`
- 实测 15 条夹具用例全部 OK；末行 `ROSTER-DIFF-SELFTEST: PASS`；退出码 rc=0。
- 覆盖含：未登记活跃必红、队列在册必绿、台账在飞必绿、历史续段 RUNNING 在册、监察位豁免、o_ 主控不扫、超窗不入选、空轨迹不点名、收口行 / 已交付待验行 / prose 在飞不混入在册集、验收在飞行只取验收列 id。

### 6.2 独立实跑（首轮，命令：`python3 data_scripts/check-agent-roster-diff.py`）

- 头部行：`ROSTER-DIFF agents_dir=…/agents window=30min active_s=8 registered=5 excluded_supervisor=1`
- 末行：`ROSTER-DIFF: FAIL（差集内未登记且活跃代理 7 个：s_000vA4qj1aK, s_000vAVk2pc3, s_000vYF3u4ST, s_000vYLgoMcT, s_000vYLgogWK, s_000vltuOHfb, s_000vltum1Lg）`；rc=1。
- 逐个回源轨迹首条归类（队列 RUNNING 与台账在飞均无此 id）：
  1. `s_000vA4qj1aK` —— 独立验收兄弟代理（验收 `check-ledger-status.py` 修改）；在跑未登记，非僵尸死单。
  2. `s_000vAVk2pc3` —— 写码兄弟代理（修㊷ `check-ledger-status.py`）；在跑未登记，非僵尸死单。
  3. `s_000vYF3u4ST` —— 全门禁体检 / 盘点兄弟代理；在跑未登记，非僵尸死单。
  4. `s_000vYLgoMcT` —— 写码兄弟代理（Q-874 后台入口守卫残留收口）；在跑未登记，非僵尸死单。
  5. `s_000vYLgogWK` —— 本单写码代理自身（轨迹首条即「把 check-agent-roster-diff.py 接进 rule-gate.sh」任务书）。
  6. `s_000vltuOHfb` —— 写码兄弟代理（E9 修订标文书同步）；在跑未登记，非僵尸死单。
  7. `s_000vltum1Lg` —— 本验收代理自身（当前验收单执行体，workspace 目录同名）。
- 归类汇总：真未登记在飞的僵尸 / 死单 0 个；7 个全部为活工作区在跑的写码 / 验收 / 体检兄弟代理，或执行代理自身。
- 常驻监察位 `s_000vs16A0h6`：本轮在 30 分钟窗内，`excluded_supervisor=1`，未进入 fail 名单。排除依据 `check-agent-roster-diff.py:46`（`SUPERVISOR_ID = "s_000vs16A0h6"`）、`:211-213`（监察位豁免计数）；selftest「排除-监察位必豁免」用例 OK。

### 6.3 复跑（最新，命令同上）

- 头部行：`active_s=8 registered=10 excluded_supervisor=0`（监察位轨迹 mtime 已出 30 分钟窗，本轮不入候选）。
- 末行：`ROSTER-DIFF: FAIL（差集内未登记且活跃代理 3 个：s_000vltuOHfb, s_000vltuQFhF, s_000vltubBqF）`；rc=1。
  - `s_000vltuQFhF` —— 写码兄弟代理（修 `check-incident-ledger.py`）。
  - `s_000vltubBqF` —— 写码兄弟代理（补两脚本 `--selftest` 双向自测）。
  - `s_000vltuOHfb` —— 同 6.2 第 6 项。
- 三轮差集 id 全部为活工作区在跑代理或执行代理自身；点名数量与 tools 数随活工作区状态漂移，判红方向与口径以脚本为准。

### 6.4 D 项判断

- 差集当前点不到任何「死透未收口的僵尸」；被点名对象与 ㊹/79 同属调度运行态口径。作为审计观察闸，把「活跃却未在队列 / 台账在册」暴露出来是有信号价值的；但现有口径未豁免执行代理自身、也未给刚派单未回写的代理留宽限，活工作区下会每轮恒红（详见 §8 问题 1）。

## 7. E · 配套闸核验

- 补偿渠道校验：命令 `bash data_scripts/rule-gate.sh --check-compensation`；末行
  `GATE-COMPENSATION: PASS（audit 59 条渠道全部在册，blocking 27 条补偿为 null，渠道字典 8 个）`。
- 接线孤儿校验：命令 `python3 data_scripts/check-gate-wiring.py`；末行
  `GATE-WIRING: PASS（90 个门禁均接线；历史孤儿基线 0 个）`。roster-diff 已不在孤儿基线。
- 渠道在册核对：g86 补偿渠道 `dispatch_realtime`、`full_gate_round` 均在顶层 `compensation_channels` 字典在册（字典 8 个：closing_report_check / full_gate_round / handover_report / dispatch_realtime / ci_compile_contract / pre_push_guard / index_regen_review / manual_recheck）。

## 8. 新发现问题（逐条带处置状态与归属）

1. **差集口径未豁免自身 / 未设登记宽限 —— 待裁，归属调度层 / 闸 owner。**
   - 现象：g86 差集未排除执行代理自身（写码 / 验收 self），也未排除刚派单、尚未回写队列 RUNNING 或台账在飞的兄弟代理；活工作区多代理下每轮恒 FAIL，全量清单长期带红，存在「恒红久了被无视、等同于没有闸」的风险，（处置：待裁，本报告未记录处置）
   - 依据：实测三轮差集点名对象全部为在跑兄弟代理或执行代理自身（§6.2、§6.3）；写码报告 §7.3 已将「执行代理自身口径」列为待裁交接，本验收方不复用其结论，独立复跑确认现象成立。
   - 建议方向（交 owner 裁定，本单不动手）：补 self-id 豁免；或设登记宽限窗（派单 N 分钟内不点名）；或只点名超窗仍未登记者；tools=0 空轨迹已归 ㉗ 守卫，维持现状，（处置：待裁，本报告未记录处置）
   - 状态：待裁，未在本单改判据。
2. **既有 label ④ 重号（g04 / g05）—— 挂账核对，归属编号治理 owner，非本单引入。** （处置：待裁，本报告未记录处置）
   - 依据：HEAD 基线 `gate-levels.json` total 85 即已存在重复 label `④`；本单 g86 编号 `86` 无重号，（处置：待裁，本报告未记录处置）
   - 状态：挂账，交编号治理 owner 核对是否 g05 标签应为 ⑤ 之后的序号；不阻断本单接线收口，（处置：待裁，本报告未记录处置）
3. **并发共享 `/tmp/.gate_timing.tsv` 残留 —— 观察挂账，归属门禁机制 owner，非 g86 接线引入。** （处置：待裁，本报告未记录处置）
   - 现象：多轮 rule-gate 并发时，阻塞档运行目录无 g86 产物，但耗时表仍可能残留并发全量轮写入的 g86 行（实测残留 `2321ms rc=1` 来自 `/tmp/.gate_run_10458`），（处置：待裁，本报告未记录处置）
   - 影响：仅耗时复盘表口径，不改变 blocking 失败清单判定；建议后续按运行目录隔离 tsv 或启动时按本轮产物重建，（处置：待裁，本报告未记录处置）
   - 状态：观察挂账，（处置：待裁，本报告未记录处置）
4. **既有存量红项非本单引入 —— 归属各既有闸 owner。** （处置：待裁，本报告未记录处置）
   - 全量 24 项 FAIL、blocking-only 5 项 FAIL 中，除 g86 外均为既有 live-queue / 回执证据 / 锚点卡 / CI 网络类 audit 与瞬态红；本单未新增其它欠账，（处置：待裁，本报告未记录处置）

## 9. 红线自查与收口自检

- `git status --porcelain` 核验：本单两份跟踪脚本 `data_scripts/rule-gate.sh`、`data_scripts/gate-levels.json` 为 M；两份报告 / 锚点卡为未跟踪 `??`。工作树其余 M 文件（app/src 下 kt、其它 data_scripts、docs）为并发它单未提交改动，非本单产物；本单两份脚本 diff 已逐行核对，仅含 g86 段。
- 写码报告红线核对：报告内提及的命令预检仅 `bash -n data_scripts/rule-gate.sh` 与 `python3 -m py_compile data_scripts/check-agent-roster-diff.py`（报告 :110、:111、:159），属允许的语法预检；未出现实际 `git add/commit/push/revert/checkout`，未出现 gradle / kotlinc / javac / assemble。
- 闸脚本本体 `data_scripts/check-agent-roster-diff.py` 无 git diff，本单未改判据。
- 收口自检命令与末行：
  - `python3 data_scripts/check-onboarding.py` → `ONBOARD: PASS（12 份报告；样板已接通四份必读）`
  - `python3 data_scripts/check-count-drift.py` → `COUNT-DRIFT: PASS`
- 验收方自查：零写入脚本 / 代码 / 它单文档；零 git 写操作；零本地编译（只读实跑 python / bash 门禁脚本，未跑 gradle/gradle/javac/kotlinc）。

## 10. 未验证项（如实声明）

- 未跑云端 CI：本单无编译产物；按禁令未跑任何本地构建工具。
- 差集内各兄弟代理「是否已收口未回写台账」未逐个回源队列 / 台账原文定性，交调度层对账；本单只判定其当前不在在册集。
- g86 在 30 分钟窗外大批历史 s_ 目录仅 stat 不读轨迹体，高压并发下耗时未压测（本轮实测全量 g86 纯执行 2.12s）。
- `--fast` 档下 g86（tier=fast）的入档行为由既有 `gate_active` 档位过滤逻辑推导，本验收方未单独实跑 `--fast` 档取末行。

## 10补、改坏推演（素材均出自上文实录，未新增事实）

- 若「接上了但被永久跳过」：§5.2 `--blocking-only` 实跑 g86 控制台行为 `SKIP(audit)`、未进 blocking 失败清单，阻塞档运行目录无 `g86.out/.rc/.ms` 产物；§5.3 默认全量实跑 g86 真启动、真出 `ROSTER-DIFF: FAIL`，未被静默跳过。
- 若 audit 定级变相放行：§5.4 判断 FAIL 在全量清单可见、补偿渠道 `dispatch_realtime` / `full_gate_round` 在册（§7），未把 FAIL 降级成 say 提示；audit 只是不进 blocking 阻断集。
- 若差集恒红久了被无视：§8 问题 1 已登记——差集未豁免执行代理自身、未给刚派单未回写代理留宽限，活工作区多代理下每轮恒 FAIL；收窄方向（self-id 豁免 / 登记宽限窗 / 只点名超窗未登记者）交调度层与闸 owner 裁定，本单未改判据。
- 若既有 `④` label 重号被算到 g86 头上：§3 与 §8 问题 2 回源 HEAD 基线 `gate-levels.json`（total 85）即已存在 g04/g05 重号，非本单 g86 引入；g86 编号 `86` 全表唯一。
- 未覆盖边界：`--fast` 档入档行为未单独实跑取末行（§10）；30 分钟窗外大批历史 s_ 目录仅 stat 不读轨迹体，高压并发耗时未压测（§10，本轮全量 g86 纯执行 2.12s）。
