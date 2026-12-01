锚点卡：docs/锚点/接线roster-diff进rule-gate.md

# 修复-接线 roster-diff 进 rule-gate（Q-864 反向差集闸主线接线）

## 0. 守则回执

- 指纹（`python3 data_scripts/check-onboarding.py --emit` 实测，开工前现取磁盘版本）：
  docs/机制-总控必读.md=2de970a10807；docs/机制-子代理必读.md=bb14d074664d；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43
- 逐字引用 1：「你不接追加任务；改完即交报告，不再等新指示。」（docs/机制-子代理必读.md:16）
- 逐字引用 2：「不许 add/commit/push/revert/checkout——提交由总控统一做。」（docs/机制-子代理必读.md:17）
- 逐字引用 3：「不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」（docs/机制-子代理必读.md:18）
- 适用条款：R57 一条缺陷一单（只接 Q-864 闸的主线接线，域外问题进 §7 交接节不动手）；禁 git 写操作（本单未做任何 add/commit/push/revert/checkout）；禁本地编译（仅 `python3 -m py_compile` 语法预检与 `bash -n`，未跑 gradle/kotlinc/javac）；§1 证据链（改前/改后对照 + grep 回证 + 未验证项显式声明）；文件域独占（只动 rule-gate.sh、gate-levels.json 与本报告/锚点卡）。

## 1. 任务与范围

- 任务来源：本棒派单——`data_scripts/check-agent-roster-diff.py`（Q-864 新建，Q-864-L1 已修队列 latch，selftest 15 例 PASS）处于「已修未接线」状态，属机制缺陷挂账；要求把它接进 `data_scripts/rule-gate.sh` 主线门禁，并在 `data_scripts/gate-levels.json` 正确登记档位。
- 闸性质：反向差集闸。既有 ㊹ 调度合规 / ㉗ 子代理存活 / 79 队列存活只做正向（在册 → 轨迹存活；零工具调用 → 台账留档）；本闸补反向方向：近窗活跃 `s_` 代理 − 队列 RUNNING id − 台账在飞 id − 常驻监察位，差集内 `tools>0` 逐个 FAIL 点名。
- 本单交付：
  1. `rule-gate.sh` 分配未占用编号 **g86 / 86**，登记进只读并行池并补执行块；
  2. `gate-levels.json` 登记 g86：level=`audit`，tier=`fast`，补偿渠道 `dispatch_realtime` + `full_gate_round`；
  3. 本报告与配套锚点卡。
- 明确不做：不改闸脚本判据；不改其它门禁编号与口径；不升级 blocking；不跑本地编译；不做任何 git 写操作。

## 2. 改动清单（文件:行 + before/after）

### 2.1 `data_scripts/rule-gate.sh`

- 改动 1：并行池预登记段（g83 之后、RETIRED g84 注释之前）。
  - before：无 roster-diff 登记，脚本目录存在但编排器零调用（54 门禁接线闸口径下属孤儿）。
  - after（`data_scripts/rule-gate.sh:380`）：
    ```
    pool_reg g86 "在册反向差集" "python3 data_scripts/check-agent-roster-diff.py"
    ```
  - 入池理由：脚本主流程只读（读队列/台账/轨迹目录，不写 docs、不碰 git；写操作仅存在于 `--selftest` 临时夹具），与池内 g27/g70 等轨迹扫描闸同口径。
- 改动 2：执行块（g85 APK 预算块之后、存量留痕摘要之前）。
  - before：无 g86 执行块。
  - after（`data_scripts/rule-gate.sh:1397-1411`）：注释说明补反向方向的来由与 audit 定级理由；`gate_active g86` 守卫；`pool_reap g86; pool_read g86` 回收池内结果；rc=0 取 `ROSTER-DIFF: PASS|SKIP` 走 ok；非 0 取 FAIL 行走 bad；`tick_end` 记耗时与退出码；守卫假时 `skip_audit`。
  - 编号归属：既有编号 ①~㊿ 与 51~85 均已占用（gate-levels.json `g01`~`g85`），86 为下一个顺序号，无重号、无插猜测。

### 2.2 `data_scripts/gate-levels.json`

- 改动 1：顶层 `updated` 由 `2026-11-30` 刷为 `2026-12-01`（本棒登记日）。
- 改动 2：g85 条目之后追加 g86 条目（`data_scripts/gate-levels.json:1374-1392`）：
  - `id`: `g86`；`label`: `86`；`name`: `在册反向差集`；`script`: `check-agent-roster-diff.py`；`nature`: `bad`；`scope`: `live-queue`；`level`: `audit`；`tier`: `fast`；`added`: `2026-12-01`。
  - `reason`：写明反向差集口径、定 audit 理由（活工作区兄弟代理与刚收口未出窗代理属调度运行态抖动，与 ㊹/79 同口径，不挡代码 push）、误报边界（未出窗已收口代理被点名属口径内行为；tools=0 空轨迹归 ㉗；缺目录/缺台账判 SKIP rc=0；识别不出状态不猜在飞，保守不假绿）。
  - `compensation.channels`: `["dispatch_realtime", "full_gate_round"]`；`note`: 调度层派单前实时核对差集 id（在跑补登队列、已收口回写台账）；全量 gate 每轮复跑，收口单核对差集清零。

## 3. grep 回证（改动确已写入）

```
$ grep -n "roster-diff\|g86\|86在册\|在册反向差集" data_scripts/rule-gate.sh data_scripts/gate-levels.json
data_scripts/rule-gate.sh:380:pool_reg g86 "在册反向差集" "python3 data_scripts/check-agent-roster-diff.py"
data_scripts/rule-gate.sh:1397:# 86 在册↔活跃反向差集（Q-864，2026-12-01 接线；脚本本体 data_scripts/check-agent-roster-diff.py）。
data_scripts/rule-gate.sh:1404:if gate_active g86; then
data_scripts/rule-gate.sh:1405:pool_reap g86; pool_read g86
data_scripts/rule-gate.sh:1410:tick_end g86 "在册反向差集" "$PG_RC" "$PG_MS"
data_scripts/gate-levels.json:1375:   "id": "g86",
data_scripts/gate-levels.json:1378:   "script": "check-agent-roster-diff.py",
```

JSON 结构回证（86 条闸，audit 59 / blocking 27，g86=86/audit/fast）：

```
$ python3 -c "...json 计数..."
total 86 audit 59 blocking 27
g86 86 audit fast check-agent-roster-diff.py
```

## 4. 三节自检

### 4.1 二阶三阶影响

- 直接效果：roster-diff 从「脚本存在但编排器零调用」变为全量 gate 每轮实跑；54 门禁接线闸不再把它计为孤儿。
- 二阶影响：
  - 51 自测覆盖闸：roster-diff 自带 `--selftest`，不进 selftest 欠账基线；实测 debt 仍为既有的 check-current-truth.py / check-feature-inventory.py 两条，本单未新增欠账。
  - 分级过滤：g86 定 audit，`--blocking-only` 模式按既有 `gate_active` 口径跳过；`--fast` 档因 tier=fast 参与；全量模式照常出结论。
  - 并行池：g86 与池内既有只读闸并发，stdout/rc/.ms 落独立文件，不共享 shell 变量，不与其它闸写同一产物。
- 三阶影响：差集清单此后可作为 ⑨ 并发上限、㊶ 队列台账一致、㊹ 调度合规的输入对照；若日后台账状态词新增在飞同义词，本闸 `_is_inflight` 与上游 `norm_ledger_status` 需同步补词（脚本既有口径对齐上游，未造第二套词表）。
- 维护成本：新增 1 条闸登记、0 个新概念；闸名/编号与既有 live-queue 组（79/㊹/㉗）同风格。

### 4.2 自查反例与改坏推演（反例与边界：先假设接法是错的，找推翻证据）

1. **若 g86 误进并行池**：反例是脚本主流程有写仓动作——逐行核实 `check-agent-roster-diff.py`：docs/队列/台账只 `open(...encoding=...)` 读，无写调用、无 git 调用；`--selftest` 才写 `tempfile.mkdtemp` 临时目录且跑完 `shutil.rmtree` 删除；门禁调用不带 `--selftest`，入池成立。
2. **若 audit 定级会假绿**：反例是 audit 项在全量模式不出结论——实际 `gate_active` 只在 `--blocking-only` 跳过 audit，全量模式 g86 仍实跑；rc=1 走 bad 登记失败清单，与 ㊹/79 等同口径，未把 FAIL 降级成 say 提示（避免 ㊾ 空集假绿同类结构）。
3. **若编号撞号**：反例是 86 已被占用——grep gate-levels.json 全量 label/id，末位为 g85/85，86 空闲；JSON 计数 total 86 与闸数一致，无重号。
4. **若补偿渠道幽灵化**：反例是 audit 引用未注册渠道——`dispatch_realtime`、`full_gate_round` 均在顶层 `compensation_channels` 在册；`--check-compensation` 校验 PASS（见 §5.2）。
5. **空数据边界**：无 agents 目录或队列/台账缺失时脚本判 SKIP rc=0，不造噪声红；本闸执行块 rc=0 同时接纳 PASS 与 SKIP 两种串。
6. **活工作区抖动**：刚收口代理轨迹未出 30 分钟窗会落差集被点名，属脚本口径内行为（调度层回写台账即消除），不是本接线引入的误判。

### 4.3 认知成本

- 新增抽象：无。g86 复用既有池登记/回收/计时/分级过滤全套机制，未新造开关或新产物目录。
- 命名：`在册反向差集` 与脚本 docstring「调度登记反向差集闸」一致；执行块变量 `RD86/RC86` 沿用既有两位字母+闸号命名习惯。
- 接手人理解路径：先看 gate-levels.json g86 条目（定级/补偿/边界），再看 rule-gate.sh:1397-1411 执行块，最后看脚本判据；三层各自单点可回源。

## 5. 自测与实跑记录

### 5.1 脚本双向自测（`--selftest`，临时目录跑完即删）

命令：`python3 data_scripts/check-agent-roster-diff.py --selftest`

```
ROSTER-DIFF-SELFTEST: PASS
```

15 条夹具用例全部 OK（未登记活跃必红 / 队列在册必绿 / 台账在飞必绿 / 历史续段 RUNNING 在册 / 监察位豁免 / o_ 主控不扫 / 超窗不入选 / 空轨迹不点名 / 收口行·已交付待验行·历史追加账·验收在飞写码 id·prose 在飞均不入册 / 验收在飞行验收 id 在册）。

### 5.2 静态预检与机制闸

- `bash -n data_scripts/rule-gate.sh`：OK（shell 语法预检；非编译）。
- `python3 -m py_compile data_scripts/check-agent-roster-diff.py`：OK（仅 python 允许的语法预检；未跑 gradle/javac/kotlinc）。
- 补偿渠道在册校验：`bash data_scripts/rule-gate.sh --check-compensation` 末行：
  ```
  GATE-COMPENSATION: PASS（audit 59 条渠道全部在册，blocking 27 条补偿为 null，渠道字典 8 个）
  ```
- 54 门禁接线闸：`python3 data_scripts/check-gate-wiring.py` 末行：
  ```
  GATE-WIRING: PASS（90 个门禁均接线；历史孤儿基线 0 个）
  ```

### 5.3 全量门禁实跑（默认全量，非 blocking-only、非 fast）

命令：`bash data_scripts/rule-gate.sh`（后台跑完全程，输出落 `/tmp/gate_roster_wire.log`，机读表 `/tmp/.gate_timing.tsv`）。

g86 池内产物（`/tmp/.gate_run_*/g86.out`，rc=1，纯执行 2924ms）：

```
ROSTER-DIFF agents_dir=/home/user/.doubao/agent_mode/workspace/.sessions/38454122521460994/agents window=30min active_s=7 registered=5 excluded_supervisor=1
  FAIL s_000vA4qj1aK tools=4（队列 RUNNING 与台账在飞均无此 id；若已收口请回写台账，若在跑请补登队列）
  FAIL s_000vAVk2pc3 tools=59（队列 RUNNING 与台账在飞均无此 id；若已收口请回写台账，若在跑请补登队列）
  FAIL s_000vYF3u4ST tools=62（队列 RUNNING 与台账在飞均无此 id；若已收口请回写台账，若在跑请补登队列）
  FAIL s_000vYLgoMcT tools=102（队列 RUNNING 与台账在飞均无此 id；若已收口请回写台账，若在跑请补登队列）
  FAIL s_000vYLgogWK tools=89（队列 RUNNING 与台账在飞均无此 id；若已收口请回写台账，若在跑请补登队列）
  FAIL s_000vYm03MtK tools=63（队列 RUNNING 与台账在飞均无此 id；若已收口请回写台账，若在跑请补登队列）
ROSTER-DIFF: FAIL（差集内未登记且活跃代理 6 个：s_000vA4qj1aK, s_000vAVk2pc3, s_000vYF3u4ST, s_000vYLgoMcT, s_000vYLgogWK, s_000vYm03MtK）
```

gate 控制台 g86 行（日志第 383 行）：

```
86在册反向差集                       FAIL    FAIL s_000vA4qj1aK tools=4 … FAIL s_000vAVk2pc3 tools=59 … FAIL s_000vYF3u4ST tools=62 … FAIL s_000vYLgoMcT tools=102 …
```

末行结论（日志第 473 行）：

```
GATE: FAIL —— 失败步骤清单（25 项；全量）：
```

如实记录（不掩盖）：

- 本次全量 25 项失败中，g86 是本单新接入的一项；其余 24 项为既有 live-queue / 历史台账 / 文档回执 / CI 网络类 audit 与瞬态红（⑨并发上限、⑱队列满槽、⑲锚点卡、⑭回执证据、㉖接手链、㊳子代理熔断、㊵提交路径分离、㊷清单状态词、㊸验收积压深度、㊹调度执行合规、㊽未推送报告回执、㊿无等待条款、51自测覆盖、55永远找问题、57空槽即红、60主AI空等、62锚点行号、69CI三同时、70空转盘点、74锚点规范化、75提交域纯度、78判据证据对齐、80事故台账自洽、82视觉与运作代码分离）。
- g86 差集 6 个 id 中含本写码代理自身（s_000vYLgogWK）与会话内兄弟代理；该沙箱执行代理未在队列/台账登记在飞，属活工作区快照口径，非代码编译/回源类阻断缺陷；g86 定级 audit，`--blocking-only` 下跳过，不挡代码 push。
- 任务书点名的 M13 心跳闸瞬态红归属 `check-mechanism-audit.py`（M-58 登记）；本次 rule-gate.sh 全量输出里未出现该闸条目（该脚本未被本编排器拉起，见 §7 交接 1），故本批 25 项中不含 M13 心跳红。
- 差集清单随活工作区状态漂移：复跑数值（active/registered/tools 数）可能变化，判红方向与口径以脚本为准。

## 6. 未验证项

- 未跑云端 CI：本单无编译产物；按禁令未跑 gradle/kotlinc/javac，仅 python `py_compile` 与 `bash -n` 语法预检。
- 未单独复跑 `--blocking-only` 与 `--fast` 两档下的 g86 分支：跳过/入档行为由既有 `gate_active` 分级过滤逻辑推导（audit→blocking-only 跳过；fast→fast 档参与），未在两档实跑取末行。
- 差集 6 个 id 的真实在飞/收口状态未逐个回源队列/台账原文核对；是否已收口未回写台账，交调度层对账。
- g86 在 30 分钟窗口外的大批历史 s_ 目录仅 stat 不读轨迹体，并发高压下的耗时未压测（本次实测 2.924s）。
- 本报告与锚点卡落盘后，会被 ⑭/㊽/55 等回执与问题发现闸纳入下一轮全量扫描；本棒工作树未提交，回执指纹以磁盘现行版本为准。

## 7. 新发现问题（交接，未在本单动手；状态词逐条标注）

1. **`check-mechanism-audit.py`（M13 心跳闸）未接编排器——待裁**：`grep -n "mechanism-audit" data_scripts/rule-gate.sh data_scripts/gate-levels.json data_scripts/pre-push-check.sh` 零命中；M13 60s 心跳瞬态红（M-58 OPEN）在门禁集里不可见。建议机制 owner 判定补接线与档位，或显式登记进 wiring 基线；本单不动，状态：待裁。
2. **51 自测覆盖基线与实测漂移——待裁**：实测缺 `check-current-truth.py`、`check-feature-inventory.py` 两条，而 `selftest-baseline.json` debt 集合为 `check-drift.py`、`check-push-window.py`；两套名单不一致，交 g51 owner 核对基线只许缩小的口径，状态：待裁。
3. **执行代理自身口径——待裁**：g86 现有排除位仅常驻监察位 `s_000vs16A0h6` 与 `o_` 前缀主控；调度沙箱内正在执行的写码/验收代理自身若未登记在飞，会被点名为差集成员。是否补「本闸运行自身 id」豁免或要求调度层派单即登记台账，交调度层判定；脚本保守方向（不漏注册）优先，未自行加豁免，状态：待裁。
4. **台账旧行措辞——已入队上游口径**：「验收在飞」混排行、裸 `RUNNING` 无在飞标记的旧行解析口径沿用上游保守方向；状态词标准化建议随 `norm_ledger_status` 一并补，本单只登记不改动，状态：已入队。
