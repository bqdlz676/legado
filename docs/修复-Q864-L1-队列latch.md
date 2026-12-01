锚点卡：docs/锚点/Q-864-反向差集闸.md

# 修复-Q864-L1 队列「历史追加账」latch 不复位（反向差集闸假红）

## 一、任务与范围

承接独立验收 `s_000vLOFBwgB` 揪出的 Q-864 L1 缺陷：`data_scripts/check-agent-roster-diff.py` 解析 `docs/派单队列.md` 时，遇「历史追加账」小节标题后 latch 不复位，标题之后的主表续行不再进入「队列来源在册集」。真实队列里该标题在 L110、主表 6 列行一直续到文件 EOF（L832/L833/L837 仍有 RUNNING 行），导致队列侧在册集整段为空。后果：某活跃代理若**只登队列未登台账**，会被反向差集闸误报为「未登记差集」＝假红。

本单只修这一处解析健壮性：不动闸机理、不加新判据维度、不改台账解析通路。基线 HEAD `78099c10`；未碰真实 `docs/` 业务文件、未 git 写、未本地编译（仅 `py_compile` 语法预检）。

## 二、缺陷定位（修前事实回源）

真实队列布局三段：

1. L9–108：主表 6 列（表头 L9 `| 序号 | 派单标题 | 创建时间 | 状态 | 依赖 | 文件域/判据锚 |`）；
2. L110：`## 历史追加账（不参与状态机解析）`；L114 起为早期 4 列留档行，L114–136 共 23 行全部 4 列；
3. L138 起：主表 6 列行直接续到 EOF，无新小节标题；L832/L833/L837 为续段 RUNNING 行。

修前代码（`:103-117` 旧版）：`in_history` 在命中标题时置 `True`，此后 `if in_history or not line.lstrip().startswith("|"): continue`——`in_history` 再也没有复位出口。历史段之后回归的主表续段被一并跳过。

旧逻辑在真实队列上实测（独立复演，不走脚本交付路径）：

```
修前队列侧在册集: []
修后队列侧在册集: ['s_000vLRCP2Zp', 's_000vLRCPZSc', 's_000vjN0NZbB']
```

修前队列侧贡献为空；这三个续段 id 当时靠台账在飞行才进在册集，一旦出现「只登队列续段、台账未登」的活跃代理即假红。

## 三、改动清单（文件:行，before / after）

唯一改动脚本：`data_scripts/check-agent-roster-diff.py`；未触碰其他脚本，未改真实 `docs/派单队列.md` / `docs/派单台账.md`。

### 3.1 队列解析 latch 双通路复位（`:102-127`）

before（旧）：

```python
    if os.path.isfile(queue_path):
        in_history = False
        with open(queue_path, encoding="utf-8") as fh:
            for line in fh:
                # M-01：「历史追加账」小节为早期 4 列留档，不参与状态机解析
                if line.startswith("##") and "历史追加账" in line:
                    in_history = True
                    continue
                if in_history or not line.lstrip().startswith("|"):
                    continue
                cells = _cells(line)
                if len(cells) < 4:
                    continue
                # 队列 6 列：序号｜标题｜创建时间｜状态｜依赖｜文件域/判据锚
                if "RUNNING" in cells[3].upper():
                    ids |= set(ID_RE.findall(line))
```

after（新）：

```python
    if os.path.isfile(queue_path):
        in_history = False
        with open(queue_path, encoding="utf-8") as fh:
            for line in fh:
                # M-01：「历史追加账」小节为早期 4 列留档，不参与状态机解析。
                if line.startswith("##") and "历史追加账" in line:
                    in_history = True
                    continue
                # 其他小节标题 = 历史段已收尾，latch 复位回主表解析（双保险）。
                if line.startswith("##"):
                    in_history = False
                if not line.lstrip().startswith("|"):
                    continue
                cells = _cells(line)
                # Q-864-L1：历史小节内出现非 4 列表行 = 主表续段回归。真实队列
                # 历史段后无新标题、主表行直接续到 EOF；latch 若不解除，续段
                # RUNNING 行整段漏入不了在册集，只登队列未登台账的活跃代理会被
                # 假红点名为"未登记差集"。历史 4 列留档行仍留在 latch 内不计。
                if in_history and len(cells) != 4:
                    in_history = False
                if in_history:
                    continue
                if len(cells) < 4:
                    continue
                # 队列 6 列：序号｜标题｜创建时间｜状态｜依赖｜文件域/判据锚
                if "RUNNING" in cells[3].upper():
                    ids |= set(ID_RE.findall(line))
```

两条复位通路：

- **标题通路**：历史标题之外的其他 `##` 小节标题出现时，`in_history` 置 `False`（双保险，兜未来历史段后再起新小节标题的布局）；
- **列数通路**：历史段内只认 4 列留档行；一旦出现非 4 列的 `|` 行，即判定主表续段回归，解除 latch 并按主表行列判 RUNNING。历史段 23 行实测全为 4 列，主表续段为 5/6/7/8 列混排，列数分界在真实文件上成立。

保留原有意图：历史追加账段内的 4 列留档行（含旧 RUNNING 字样）仍留在 latch 内，不入在册集；没有把历史段整段放开。

### 3.2 selftest 夹具补三段布局（`:296`、`:311-315`、`:342-344`）

- `:296` 新增夹具代理 `s_RESUME00015`（tool_rows=1，近窗活跃）；
- `:311-315` 队列夹具改为「主表段 → 历史追加账段（4 列）→ 主表续段」三段：历史行由旧夹具误写的 6 列改回真实 4 列，续段追加 `| Q-T3 | z | t | RUNNING（s_RESUME00015） | - | - |`；
- `:342-344` 断言保留「历史段内 RUNNING 不计」，新增两条：续段 RUNNING 计入在册集、续段在册代理不被假红点名。

## 四、grep 证据（改动真的写入）

```
$ grep -n "in_history|s_RESUME00015|Q-864-L1|len(cells) != 4" data_scripts/check-agent-roster-diff.py
103:        in_history = False
108:                    in_history = True
112:                    in_history = False
116:                # Q-864-L1：历史小节内出现非 4 列表行 = 主表续段回归。
120:                if in_history and len(cells) != 4:
121:                    in_history = False
122:                if in_history:
296:        _write_fixture_agent(agents, "s_RESUME00015", tool_rows=1)
315:                     "| Q-T3 | z | t | RUNNING（s_RESUME00015） | - | - |\n")
343:            ("在册集-历史后主表续段RUNNING计入", "s_RESUME00015" in registered),
344:            ("续段在册代理不被假红点名", "s_RESUME00015" not in fail_ids),
```

旧的单出口 `if in_history or not line...continue` 行已不存在（grep 该串零命中），旧路径无残留兼容层。

## 五、验证记录

### 5.1 `--selftest` 双向夹具自测（RC=0）

```
$ python3 data_scripts/check-agent-roster-diff.py --selftest 2>&1 | tail -1
ROSTER-DIFF-SELFTEST: PASS
```

15 例全 OK：坏样本未登记活跃必红；队列在册 / 台账在飞 / 历史后主表续段在册三通路必绿；监察位豁免；`o_` 主控不扫描；超窗老轨迹不入选；在册外空轨迹不点名；收口行、已交付待验行、历史追加账段、验收在飞行写码 id、正文 prose「在飞补登」均不混入在册集；验收在飞行验收 id 在册。

### 5.2 `/tmp` 临时队列复现真实三段布局（RC=0，跑完即删）

造临时 agents/docs：续段只登队列（`s_REPRO00001`，未登台账）、历史段留档（`s_REPRO00002`）、真未登记活跃（`s_REPRO00003`）。队列文件历史标题在中间、主表续到末：

```
registered: ['s_REPRO00001']
fail: ['s_REPRO00002', 's_REPRO00003']
REPRO: PASS
```

- `s_REPRO00001`：续段代理计入在册集，不被假红点名；
- `s_REPRO00002`：历史段内 id 不计入册（其 tools>0 仍按本闸口径进差集——历史留档本就不属在飞，与既有「收口/待回排不算在飞」口径一致）；
- `s_REPRO00003`：真未登记代理仍被点名，未被修复放水。

### 5.3 默认实跑不回归

修前基线（同工作态）末行：

```
ROSTER-DIFF: FAIL（差集内未登记且活跃代理 7 个：s_000vLOF2wiF, s_000vLOFBwgB, s_000vLv2hpBt, s_000vjN0a8YN, s_000vjNbgfOB, s_000vw1fvQSc, s_000vw1fvd0J）
```

修后末行：

```
ROSTER-DIFF: FAIL（差集内未登记且活跃代理 6 个：s_000vLOF2wiF, s_000vLOFBwgB, s_000vLv2hpBt, s_000vjNbgfOB, s_000vw1fvQSc, s_000vw1fvd0J）
```

差值归因：退出的 `s_000vjN0a8YN` 轨迹 mtime 距今 31.3 分钟，超出 30 分钟活跃窗（老化自然退出），队列/台账均无登记（queue=0 ledger=0），**不是**修复把它压成在册。留存 6 个逐项回源：`s_000vjNbgfOB` 台账命中 1 行但状态为「✅ 有条件通过（验收 s_000vLOFBwgB…）」收口行，`_is_inflight` 按 CLOSED_MARK 拒登，FAIL 成立；其余 5 个队列/台账双零，为真差集。在册集总数修前修后均为 5（三个续段 id 台账已覆盖，队列通路补齐后并集不变），未引入假绿。

### 5.4 语法预检

`python3 -m py_compile data_scripts/check-agent-roster-diff.py` 通过（COMPILE-OK）；未跑 gradle/kotlinc/assemble，编译只走云端 CI。预检产生的 `__pycache__` 已清理。

## 六、二阶 / 三阶影响

- **直接效果**：历史标题之后的主表续段 RUNNING 行重新进队列来源在册集，「只登队列续段」的活跃代理不再假红。
- **连带影响**：在册集 = 队列通路 ∪ 台账通路，本修复只扩大队列通路的解析面；台账通路 `_is_inflight` 归一逻辑未动，验收在飞行只取验收列 id 的规则未动。续段若出现 4 列主表行（列数纪律外的迷你行），在 latch 刚解除前可能被保守跳过，方向偏红不漏绿，与既有「识别不出不强行猜在飞」口径一致。
- **系统复杂度 / 维护成本**：新增两条复位通路，latch 状态机仍是单布尔量，未引入新抽象；列数分界（4 列历史 / 非 4 列主表）写进注释并附真实文件分布依据，下任可读。
- **三阶推演**：若未来队列在历史段后再起新 `##` 小节并写主表行，标题通路复位兜底；若历史段内出现 5 列以上留档行，会被列数通路误判为续段回归——当前历史段 23 行实测全 4 列，该边界在「新发现问题」节留账。

## 七、反例与边界

1. **历史段在文件末尾**（无续段）：latch 保持 `True` 到 EOF，行为与修前一致，历史行不计在册。
2. **空队列 / 缺队列文件**：`os.path.isfile` 守卫在先，latch 不初始化；缺册时脚本走 SKIP 判不了，不报噪声红。
3. **历史段内混入非表 prose**：不以 `|` 开头，latch 内跳过；解除 latch 后 prose 行同样不解析。
4. **续段首行即 4 列迷你行**：列数通路尚未解除，该行保守跳过；待后续非 4 列行解除 latch 后恢复。偏红方向，不假绿。
5. **标题措辞变体**：判定仍按 `##` 开头且含「历史追加账」四字；若上游改名，latch 永不触发，退化为全文按主表解析——属上游文档口径变更，不在本单擅自扩词表。

## 八、认知成本

改动让接手人更容易：latch 不再是「置位后单向锁死」的隐式状态，两条复位通路各有注释说明触发条件与为什么；夹具三段布局与真实队列布局一一对应，回放路径清晰。未新增概念名词；`in_history` 命名沿用旧义，只补了复位出口。

## 九、未验证项

- 未跑云端 CI（沙箱禁本地编译）；本脚本为纯 Python 闸，语法预检已过，运行态以 `--selftest` 与默认实跑为准。
- 高压并发下队列文件被并发改写时的解析一致性未压测（既有脚本为逐行流式读，无快照语义，与修前一致）。
- 续段 5/7/8 列混排行的 RUNNING 状态列定位：现状取 `cells[3]`，与主表 6 列约定一致；若混排行缺第 4 列，`cells[3]` 不报错（`len(cells) < 4` 已挡），但状态列可能错位，未逐行复核 38 条 5 列、5 条 7 列、2 条 8 列行的真实列义。

## 十、新发现问题（交接，本单未动手改）

1. **续段迷你行列义未核（待裁）**：L138 之后存在 38 条 5 列、5 条 7 列、2 条 8 列行（列数纪律 L108 要求主表只许 6 列）。`cells[3]` 状态列定位对这些混排行可能错位；建议派单给队列属主先收口列数，或在解析通路按表头列名对齐。
2. **历史段若出现非 4 列留档行会误解除 latch（待裁）**：当前靠历史段 23 行全 4 列的实测事实兜底；若上游在历史段补写 5 列以上留档行，列数通路会提前把它当主表续段解析。是否改为「历史段读到下一个 `##` 标题或 EOF 才结束」留总控裁决（真实布局历史段后无标题，故本次未上标题结束法）。
3. **本闸未接线 rule-gate.sh（已入队）**：沿用 Q-864 原始遗留，主线门禁是否挂 ROSTER-DIFF 项留主控定。

## 守则回执

守则回执：
- 指纹：docs/机制-总控必读.md=51c8e0a5b618；docs/机制-子代理必读.md=50e36992be35；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3（sha256 前 12 位，与磁盘现行文件一致）。
1. `docs/机制-子代理必读.md:17`：「不许 add/commit/push/revert/checkout——提交由总控统一做。」
2. `docs/机制-子代理必读.md:18`：「不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」
3. `docs/机制-子代理必读.md:19`：「只碰任务书白名单里的文件；工作区里别人未提交的改动（`git status` 里不是你的）**不许删、不许改、不许提交**。」
4. `docs/机制-子代理必读.md:24`：「每一处改动后用 `grep -n` 贴出真实输出（证明代码真的写入、证明旧符号真的清零）。」
- 适用条款：一条缺陷一单——只修队列 latch 不复位这一处，未动机理与判据；文件域独占——只改 `check-agent-roster-diff.py` 与两份指定新文档；禁 git 写操作——全程未 add/commit/push/revert/checkout；禁本地编译——仅 `py_compile` 语法预检，未跑 gradle/kotlinc/assemble；新发现问题入交接节，未越界改队列属主文件。
