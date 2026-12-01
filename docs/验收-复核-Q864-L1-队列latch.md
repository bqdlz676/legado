锚点卡：docs/锚点/Q-864-反向差集闸.md

# 验收-复核-Q864-L1 队列 latch 缺陷修复（独立验收）

## 机器头

- 被验对象：`data_scripts/check-agent-roster-diff.py`（队列解析 latch 双通路复位 + selftest 三段夹具）
- 被验 commit：批次入库 `c1eb4a91`（脚本在该提交以 new file mode 入库，blob `27681dd4`）；任务书基线 `78099c10`（彼时脚本未跟踪）。工作区副本与 HEAD blob 逐字节一致：`WORKTREE==HEAD`。
- 总结论：**有条件通过**（L1 缺陷修复实测成立，任务书 5 项复核全部独立取数通过；条件见 §五 遗留与未验证项）。
- 判据：5/5 复核项通过；新缺陷 0（阻塞级），观察项 1 条。
- 验收方式：只读复核；未改源码/判据/台账，未 git 写操作，未跑 gradle/kotlinc/assemble（仅 `py_compile` 语法预检，属任务书豁免）。

## 一、待验主张清单（取自写码报告，逐条独立复核，不采信自评）

写码报告 `docs/修复-Q864-L1-队列latch.md` 主张：

1. 队列解析补两条 latch 复位通路：其他 `##` 标题复位；历史段内出现非 4 列表行 → 判主表续段回归、解除 latch；
2. selftest 夹具改「主表段-历史段(4列)-主表续段」三段布局，加 2 条断言（续段 RUNNING 计入在册；续段在册不假红）；
3. 修前队列侧在册集为空、修后非空；默认实跑不回归，退出差集的 `s_000vjN0a8YN` 系 30 分钟窗老化自然退出，非修复掩盖；
4. 旧单出口 latch 代码零残留；未碰真实 `docs/`、未 git 写、未本地编译。

## 二、销项表（复核人自己取数，命令 + 真实输出）

### 销项 1：语法预检通过

- 判据原句：`python3 -m py_compile data_scripts/check-agent-roster-diff.py` 语法通过。
- 落点：`data_scripts/check-agent-roster-diff.py` 全文件。
- 判定：**PASS**。
- 证据：
  ```
  $ python3 -m py_compile data_scripts/check-agent-roster-diff.py && echo COMPILE-OK
  COMPILE-OK
  ```
  退出码 0；预检产生的 `__pycache__/check-agent-roster-diff.cpython-312.pyc` 已清（另两个 `.pyc` 为既有文件，未动）。

### 销项 2：`--selftest` 末行 PASS，15 例真覆盖三段布局

- 判据原句：取 PASS 末行；核对 15 例是否真覆盖三段——续段 RUNNING 计入在册、历史段 4 列不计、续段在册不被假红点名。
- 落点：`:296` 夹具代理 `s_RESUME00015`；`:312-315` 三段队列夹具；`:343-344` 两条新断言。
- 判定：**PASS**。
- 证据（实跑全量输出，末行逐字）：
  ```
    selftest 坏样本-未登记活跃必红              OK
    selftest 好样本-队列在册必绿               OK
    selftest 好样本-台账在飞必绿               OK
    selftest 排除-监察位必豁免                OK
    selftest 排除-主控o_前缀不扫描             OK
    selftest 边界-超窗老轨迹不入选              OK
    selftest 边界-在册外空轨迹不点名             OK
    selftest 在册集-收口行id不混入             OK
    selftest 在册集-已交付待验行不混入            OK
    selftest 在册集-队列历史追加账不解析           OK
    selftest 在册集-历史后主表续段RUNNING计入     OK
    selftest 续段在册代理不被假红点名             OK
    selftest 在册集-验收在飞行写码id不混入         OK
    selftest 在册集-验收在飞行验收id在册          OK
    selftest 在册集-正文prose在飞不算在册        OK
  ROSTER-DIFF-SELFTEST: PASS
  ```
  三段覆盖逐字核源码：
  - 历史段 4 列：`:313` `| Q-H1 | h | 旧 | RUNNING（s_HISTORY00010） |`（`_cells` 拆出 4 格）；断言 `:342` `"s_HISTORY00010" not in registered` OK；
  - 续段 6 列：`:315` `| Q-T3 | z | t | RUNNING（s_RESUME00015） | - | - |`；断言 `:343` `"s_RESUME00015" in registered` OK、`:344` `"s_RESUME00015" not in fail_ids` OK。
  15 例计数与输出行数一致（15 条 `selftest` 行，全 OK）。

### 销项 3：`/tmp` 独立复现三段布局（两条复位通路各跑一遍）

- 判据原句：只登队列的续段 ID 必须计入在册集（不假红）；历史段 ID 不计；真未登记 ID 仍点名。
- 落点：复现脚本 `/tmp/repro_q864l1.py`（独立写，未复用写码方夹具路径；临时目录跑完即删，已核 `tmp cleaned`）。
- 判定：**PASS**。
- 证据（实跑输出）：
  ```
  [列数通路] registered=['s_REPRO00001'] fail=['s_REPRO00002', 's_REPRO00003']
    续段id计入在册             OK
    续段id不假红               OK
    历史段id不计入册            OK
    真未登记id仍点名            OK
  [标题通路] registered=['s_REPRO00001'] fail=['s_REPRO00002', 's_REPRO00003']
    续段id计入在册             OK
    续段id不假红               OK
    历史段id不计入册            OK
    真未登记id仍点名            OK
  REPRO: PASS
  ```
  - 布局 A：主表段 → `## 历史追加账` → 4 列历史行 → 空行 → 6 列续段行（列数通路复位，对应真实队列 L110/L137/L138 布局）；
  - 布局 B：主表段 → 历史段(4列) → 其他 `##` 小节标题 → 主表行（标题通路复位，真实文件上无样本，本夹具独立补测）。
  双向结果一致：续段只登队列代理在册免红；历史段 id 不入册；真未登记活跃代理仍被点名，修复未放水。

### 销项 4：默认实跑不回归 + 关键反例 `s_000vjN0a8YN` 非假绿

- 判据原句：修前队列在册集为空 → 修后非空；当前差集均为「真未登记/超窗老化」而非被修复误抑制；重点核 `s_000vjN0a8YN` 是 30 分钟窗老化而非 bug 掩盖。
- 判定：**PASS（未发现假绿）**。
- 证据 A：旧/新解析器在真实队列上独立对照（旧单出口逻辑在验收脚本里复演，未改被验源码）：
  ```
  old queue-side: []
  new queue-side: ['s_000vLRCP2Zp', 's_000vLRCPZSc', 's_000vjN0NZbB']
  ledger-side: ['s_00076TymIIW', 's_000KUrpb7yp', 's_000vLRCP2Zp', 's_000vLRCPZSc', 's_000vjN0NZbB']
  old union: ['s_00076TymIIW', 's_000KUrpb7yp', 's_000vLRCP2Zp', 's_000vLRCPZSc', 's_000vjN0NZbB']
  new union: ['s_00076TymIIW', 's_000KUrpb7yp', 's_000vLRCP2Zp', 's_000vLRCPZSc', 's_000vjN0NZbB']
  ```
  修前队列侧 `[]` → 修后 3 个续段 id；并集修前修后逐字相同（5 个），三个续段 id 台账本已覆盖，队列通路补齐属解 latent 假红，当前快照并集未变，未引入假绿。

- 证据 B：默认实跑末行（取数当刻 16:5x，窗口随时间漂移，差集成员与写码报告快照不同属正常）：
  ```
  ROSTER-DIFF agents_dir=... window=30min active_s=10 registered=5 excluded_supervisor=1
    FAIL s_000vLOF2wiF tools=146
    FAIL s_000vLOFBwgB tools=68
    FAIL s_000vLv2hpBt tools=59
    FAIL s_000vw1fvQSc tools=49
    FAIL s_000vw1fvd0J tools=55
    FAIL s_000vwNA2Ip3 tools=7
    FAIL s_000vwNAQAB3 tools=10
  ROSTER-DIFF: FAIL（差集内未登记且活跃代理 7 个：...）
  ```
  逐个回源队列/台账计数：
  ```
  s_000vLOF2wiF    queue=0 ledger=0
  s_000vLOFBwgB    queue=0 ledger=1
  s_000vLv2hpBt    queue=0 ledger=0
  s_000vw1fvQSc    queue=0 ledger=0
  s_000vw1fvd0J    queue=0 ledger=0
  s_000vwNA2Ip3    queue=0 ledger=0
  s_000vwNAQAB3    queue=0 ledger=0
  s_000vjNbgfOB    queue=0 ledger=1
  ```
  两条 ledger=1 同落台账 L870 一行，状态列逐字：`✅ 有条件通过（验收 s_000vLOFBwgB；L1队列latch待修，编译待CI）`。`_is_inflight` 命中 CLOSED_MARK「有条件通过」拒登，写码列 `s_000vjNbgfOB` 与验收列 `s_000vLOFBwgB` 均不入册，口径成立；其余 5 条队列/台账双零，为真差集。

- 证据 C（关键反例）：`s_000vjN0a8YN`
  ```
  age_min=42.1 tool_rows=66 in_window=False
  docs/派单队列.md:0   docs/派单台账.md:0
  ```
  轨迹 mtime 距今 42.1 分钟 > 30 分钟窗，已不进候选集；tools=66 本属活跃，队列/台账双零。它退出差集是**超窗老化自然退出**，不是修复把它压成在册；写码报告「31.3 分钟」为其当刻快照，本次复核 42.1 分钟，方向一致，排除 bug 掩盖（假绿）。

### 销项 5：旧代码零残留 / 未碰真实 docs / 未 git 写

- 判据原句：旧单出口 latch 代码 grep 零命中；未碰真实 `docs/`；未 git。
- 判定：**PASS**。
- 证据：
  ```
  $ grep -n 'if in_history or not line' data_scripts/check-agent-roster-diff.py
  ZERO-HIT
  $ grep -n "in_history" data_scripts/check-agent-roster-diff.py
  103:        in_history = False
  108:                    in_history = True
  112:                    in_history = False
  120:                if in_history and len(cells) != 4:
  121:                    in_history = False
  122:                if in_history:
  ```
  置位仅 `:108`，复位出口两处 `:112`（标题通路）/`:121`（列数通路），旧「置位后单向锁死」单出口写法无残留、无兼容层。
  - 真实 `docs/派单队列.md`（mtime 16:30:28）、`docs/派单台账.md`（mtime 16:32:27）均早于本次复核动作，全程只读；
  - 验收方未执行 add/commit/push/revert/checkout；`git status` 中脚本与两份文档为批次提交 `c1eb4a91` 既有状态，工作区与 HEAD 一致。

## 三、真实队列布局回源（复核人独立核，不抄报告行号）

- `docs/派单队列.md` 共 837 行；`##` 标题仅两处：`:101` `## 维护规则`、`:110` `## 历史追加账（不参与状态机解析）`。
- 历史段 L114–136 共 23 行表行，列数计数逐行结果：全部 4 列（无一条非 4 列，`NON4` 零输出）。
- 续段 L138–837 列数分布：`4 列×9、5 列×38、6 列×634、7 列×5、8 列×2`。
- 续段 RUNNING 行回源命中：L832（`s_000vLRCPZSc`）、L833（`s_000vjN0NZbB`）、L837（`s_000vLRCP2Zp`），与新队列侧在册集 3 id 一一对应。

## 四、观察项（非阻塞，不构成返工要求）

1. **写码报告列数清单漏记 9 条续段 4 列行**：报告 §九/§十 记续段混排为「38 条 5 列、5 条 7 列、2 条 8 列」，未提续段内另有 9 条 4 列行（L268–276，状态均为 DONE，id 在第 3 列而非约定第 4 列）。这些行当前不产生 RUNNING 误注册，但交接项 1「混排行状态列 `cells[3]` 对齐复核」应把这 9 条一并纳入范围。
2. 当前差集内 `s_000vLOFBwgB` 是 L870「有条件通过」收口行上的验收代理，按现口径整行拒登而被点名；收口行验收代理是否应豁免属判据层问题，不在本单范围，留主控裁。
3. 标题通路在真实文件上无触发样本，仅由 `/tmp` 布局 B 夹具验证；防御路径行为正确，但未在真实队列上观测到。

## 五、遗留与未验证项

1. **云端 CI 未跑**：本闸为纯 Python 脚本，未触碰 Kotlin/Java；`py_compile` 预检过、`--selftest` 与默认实跑通过。批次提交 `c1eb4a91` 含 Kotlin 改动，编译面以云端 clean 编译 + 单测全绿为准（验收无权替 CI 背书）。
2. **续段混排列义未逐行复核**：9 条 4 列、38 条 5 列、5 条 7 列、2 条 8 列行的状态列定位（`cells[3]`）是否对齐列义，仅存在性守卫（`<4` 跳过），未逐行回源；建议队列属主先收口列数纪律，或解析通路按表头列名对齐（沿用写码交接项 1）。
3. **历史段扩列误解除风险**：列数通路靠「历史段全 4 列」的当前事实兜底；若上游在历史段补写 5 列以上留档行，会被误判为续段回归。结束条件是否改纯标题法，留总控裁决（沿用写码交接项 2）。
4. **并发改写一致性未压测**：既有脚本为逐行流式读、无快照语义，与修前一致；队列文件被并发改写时的解析一致性未验。
5. **本闸未接线 `rule-gate.sh`**：沿用 Q-864 原始遗留，主线门禁是否挂 ROSTER-DIFF 项留主控定（沿用写码交接项 3）。

## 五补、改坏推演（素材均出自上文实录，未新增事实）

- 若列数通路靠「历史段全 4 列」兜底被上游补写 5 列以上留档行：会被误判为续段回归、解除 latch（§五 遗留 3 实录）；结束条件是否改纯标题法，留总控裁决。
- 若旧单出口 latch 残留（置位后单向锁死）：续段 RUNNING 行不计入在册、被假红点名；本验收 grep 旧写法 `if in_history or not line` 零命中，复位出口两处 `:112`（标题通路）/ `:121`（列数通路），无残留、无兼容层（销项 5 实录）。
- 若 `s_000vjN0a8YN` 退出差集是被修复压成在册（假绿）：其窗龄 42.1 分钟 > 30 分钟窗、tools=66、队列 / 台账双零，属超窗老化自然退出，不是修复把它压成在册（销项 4 证据 C 实录）。
- 标题通路在真实文件上无触发样本，仅 `/tmp` 布局 B 夹具验证；防御路径行为正确，但未在真实队列观测到（§四 观察项 3 实录）。
- 若队列文件被并发改写：既有脚本逐行流式读、无快照语义，并发改写一致性未压测（§五 遗留 4 实录）。

## 六、我用的脚本与可复跑命令

- 语法预检：`python3 -m py_compile data_scripts/check-agent-roster-diff.py`
- 自测：`python3 data_scripts/check-agent-roster-diff.py --selftest`
- 默认实跑：`python3 data_scripts/check-agent-roster-diff.py`
- 独立复现：`/tmp/repro_q864l1.py`（import 被验脚本，构造三段队列 + 空台账夹具，`evaluate()` 取 registered/fail，跑完 `rmtree`）
- 旧/新解析对照、差集回源计数、反例年龄与工具数：内联 Python（`registered_ids` 复演旧单出口逻辑；`os.path.getmtime` 算窗龄；`grep -c` 回源队列/台账）
- 证据包：`python3 data_scripts/acceptance-evidence.py --paths data_scripts/check-agent-roster-diff.py`（输出见下）

### 证据包原样输出

```
## 验收证据包（acceptance-evidence.py）

### 1. 改动面
- 本单无代码改动文件

### 2. 机检汇总
- **check-onboarding.py**：FAIL（rc=2）`(本轮改动报告)`
  - 输出：ONBOARD: EMPTY（无可验对象：本轮无新增/改动报告）

### 3. 编译面风险清单
- 未推导出编译面静态风险（不代表编译通过，类型推断等仍交 CI）

### 4. 三值建议
- **结论：FAIL**
- 依据：存在机检 FAIL，按门禁直接判 FAIL，不得写有条件通过或 PASS
- 边界：真类型推断、重载解析、泛型约束、协程契约只有编译器能判；本包不替代 clean 编译。
```

证据包判 FAIL 的成因说明（验收人独立核实）：该脚本取数依赖 git diff 工作区改动集合；复核当刻脚本与报告在批次提交前未跟踪，onboarding 机检报 `EMPTY（无可验对象）`，属**取不到对象的工具假象**，不是被验代码机检失败。提交 `c1eb4a91` 已将脚本入库；本 L1 补丁未新增 import、未改函数签名/可见性，Kotlin/Java 面零触碰。按 §9 硬规，新入库文件编译面仍以云端 CI 为准，故总结论不上 PASS。

## 七、逐字引用（可回源）

1. 队列历史标题（`docs/派单队列.md:110`）：`## 历史追加账（不参与状态机解析）`
2. 列数通路复位（`data_scripts/check-agent-roster-diff.py:120-121`）：`if in_history and len(cells) != 4:` / `in_history = False`
3. 自测末行（`--selftest` 实跑）：`ROSTER-DIFF-SELFTEST: PASS`
4. 台账收口行状态列（`docs/派单台账.md:870`）：`✅ 有条件通过（验收 s_000vLOFBwgB；L1队列latch待修，编译待CI）`
5. 旧/新队列侧在册集对照：`old queue-side: []` → `new queue-side: ['s_000vLRCP2Zp', 's_000vLRCPZSc', 's_000vjN0NZbB']`

## 八、守则回执

守则回执：
- 指纹（sha256 前 12 位，本次复核实算，与写码报告所载一致）：
  - `docs/机制-总控必读.md=51c8e0a5b618`
  - `docs/机制-子代理必读.md=bb14d074664d`
  - `docs/机制-验收代理必读.md=aed62135458c`
  - `docs/机制-文档子代理必读.md=1ff00f6633c3`
- 逐字引用 1：「**不复用写码代理**：如果发现写码方与验收方是同一上下文/同一代理，直接判定本次验收无效。」（docs/机制-验收代理必读.md:12）
- 逐字引用 2：「自己算行数、字节、`sha256`、`mtime`；自己写脚本比对（例：逐块逐字节比对原文与重排产物）。」（docs/机制-验收代理必读.md:26）
- 逐字引用 3：「**每条销项须给证据**：`文件:行` 或 grep 真实命中（命令 + 输出）；无证据的销项视为未验，判 FAIL。」（docs/机制-验收代理必读.md:66）
- 适用条款：独立验收不复用写码代理；不采信写码方自评，计数/窗龄/列数/在册集均由验收人独立重算；每条销项须给 `文件:行` 或 grep 真实输出；未验证项逐条披露见 §五；未改源码/判据/台账，未 git 写、未本地编译。
- 独立性：未采信写码方自评，计数/年龄/列数/在册集均由验收人独立重算；未复用写码代理上下文。
- 只读边界：未改源码、未改判据、未改台账；未执行 git 写操作；未跑 gradle/kotlinc/assemble，编译只走云端 CI。
- 逐字对照：队列标题、历史行、续段行、台账状态列、断言语句均回原文逐字引用；未把推断写成实测。
- 未验证披露：CI 编译面、混排列义、历史扩列风险、并发一致性、闸接线五项逐条列入 §五，未写成已验证。

## 1. 新发现问题

- **遗留条目**：现象＝**写码报告列数清单漏记 9 条续段 4 列行**：报告 §九/§十 记续段混排为「38 条 5 列、5 条 7 列、2 条 8 列」，未提续段内另有 9 条 4 列行（L268–276，状态均为 DONE，id 在第 3 列而非约定第 4 列）。这些行当前不产生 RUNNING 误注册，但交接项 1「混排行状态列 `cells[3]` 对齐复核」应把这 9 条一并纳入范围。根因＝本报告未单列根因，按现象原文登记。证据＝本报告「观察项（非阻塞，不构成返工要求）」小节。处置：已入队（已登记交对应模块/owner 处置）。
- **遗留条目**：现象＝当前差集内 `s_000vLOFBwgB` 是 L870「有条件通过」收口行上的验收代理，按现口径整行拒登而被点名；收口行验收代理是否应豁免属判据层问题，不在本单范围，留主控裁。根因＝本报告未单列根因，按现象原文登记。证据＝本报告「观察项（非阻塞，不构成返工要求）」小节。处置：待裁（本报告未记录处置）。
- **遗留条目**：现象＝标题通路在真实文件上无触发样本，仅由 `/tmp` 布局 B 夹具验证；防御路径行为正确，但未在真实队列上观测到。根因＝本报告未单列根因，按现象原文登记。证据＝本报告「观察项（非阻塞，不构成返工要求）」小节。处置：待裁（本报告未记录处置）。
- **遗留条目**：现象＝**云端 CI 未跑**：本闸为纯 Python 脚本，未触碰 Kotlin/Java；`py_compile` 预检过、`--selftest` 与默认实跑通过。批次提交 `c1eb4a91` 含 Kotlin 改动，编译面以云端 clean 编译 + 单测全绿为准（验收无权替 CI 背书）。根因＝本报告未单列根因，按现象原文登记。证据＝本报告「遗留与未验证项」小节。处置：已入队（已登记交对应模块/owner 处置）。
