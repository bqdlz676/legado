# 值守 · D16 甲案 CI 与全量门禁巡检记录

> 性质：值守巡检与门禁红项归因。值守过程未改 W1–W7 业务代码、未改主源码、未替验收报告改写结论；仅观测 CI、跑门禁、逐条归因与交接。本值守报告随收口提交，只含本文件，不夹带 B / D 代理在飞路径。
> 值守时点：2026-11-29（Asia/Shanghai）。共享工作区被代码 / 文档代理并发落盘，下文所有 CI 结论与门禁计数均为对应时点快照；收口轮须以全量 `bash data_scripts/rule-gate.sh` 与 af58 终态 CI 复跑为准。
> 凭据取法：`awk -F'[:@]' '/github.com/{print $3}' ~/.git-credentials | head -1`，经 GitHub Actions REST API 与 check-runs 双路核对。

## 一、HEAD 与两布尔（最终收口）

- 分支 `main`；本地 HEAD 与 `origin/main` 一致，均为 `af58a4252c89d45c79c310732d3aa31e1826d464`。
- HEAD 提交题：`fix(D16): 后土候选测试 candidates 为 List<String>，改 startsWith/contains 修 Rhino 编译红`；改动仅 1 个测试文件 `app/src/test/java/io/legado/app/help/artifact/provider/RegistryEntityProviderTest.kt`，+2 / -2，无主源码改动。
- 两布尔（F-01 口径，最终收口）：
  1. HEAD commit：`af58a42`，已在 `origin/main`。
  2. CI 绿红：**绿**。Verify (unit tests) run `46206302423` `completed` / `success`；Screenshot frames run `46206302420` `completed` / `success`；Package 车道 run `46206309349` `completed` / `success`（test-only 车道分流，Package lane summary 豁免通过）。后态说明：起势阶段三车道曾 `in_progress` / `pending`，单测分片与截图帧在 Discover 完成后展开，落稿前已全部转 `success`；第二条重复 Package run `46207141188` 已取消，不作为证据；三车道结论以首跑 `46206309349` 为准。
- 单测：af58 后土双挂候选守护断言已随 Verify 车道四分片全量跑绿，`Aggregate & assert test totals` `success`；本地沙箱无编译链，编译面与单测结论以云端 CI 为准。

## 二、CI 链逐条留痕（按提交顺序）

### 2.1 `33827ee73d8d3ed3e2e4ed4535854f42f5e2fb6b` —— W1–W7 主体接线，Verify 红

- 提交题：`feat(D16): 第18类deity甲案W1-W7接线（18类/6表/15实体槽/46种子/四体系/骨架7条）`。
- Verify (unit tests) run `46202889853`：`completed` / `failure`。
  - 失败分片：`Unit tests shard 1/4`，job `141159930281`，`failure`；shard 2 / 3 / 4 均 `success`。
  - 唯一失败用例：`ArtifactRegistryTest > 实体链既有类别种子三至五条type合法既有槽不重复种子`。
  - 断言报错：`AssertionError`，定位 `ArtifactRegistryTest.kt:77`；失败原文口径为 plant 条目 type「plant」不在 plant 合法清单。
  - 分片汇总：843 tests completed，1 failed；`BUILD FAILED in 4m 51s`。
- Screenshot frames run `46202889879`：`completed` / `success`。
- Package 车道 run `46203670819`：`completed` / `success`。
- 根因（代码代理域，值守只读核对）：`ArtifactSchema.isValidType` 只在 `NEW_TABLES` 六张新表内查 type；plant / animal / medicine 为既有表，不在新表清单。33827ee 提交版该用例对全部实体登记统一调 `isValidType`，既有表种子因此被误判为非法 type。

### 2.2 `490ab992cfd2e9bbc2307f6b8eefd549891c9c46` —— 既有表 type 断言分支修复，三车道绿

- 提交题：`fix(D16): RegistryTest 既有表 type 断言改走 schemaTypes；isValidType 仅作用新表，修 plant 既有表误判红`；单文件 `ArtifactRegistryTest.kt`，+9 / -1。
- Verify (unit tests) run `46203895663`：`completed` / `success`（四分片 + Aggregate 全绿）。
- Screenshot frames run `46203895611`：`completed` / `success`。
- Package 车道 run `46204701696`：`completed` / `success`。
- 修法落库核对：`ArtifactRegistryTest.kt:71` 取新表名清单；`ArtifactRegistryTest.kt:80-83` `typeLegal` 分支——新表走 `ArtifactSchema.isValidType`，既有表改按 `entry.type in registration.schemaTypes` 断言。既有表 plant 登记 `schemaTypes = listOf("plant")`，种子 type 与本登记 schemaTypes 一致。

### 2.3 `d0b525bd68586ae2d1d1db2c074cab0de9f8902e` —— 主链默认装配接 RegistryEntityProvider，Verify / Screenshot 绿基线

- 提交题：`feat(D16): 名物槽默认装配接 RegistryEntityProvider 内存种子；补 deity/plant/sword 默认链命中回归测试`；主源码 `ArtifactSlots.kt`、`BubbleResolver.kt` 与回归测试 `ArtifactBubbleProviderTest.kt`。
- Verify (unit tests) run `46204739423`：`completed` / `success`。四分片 `Unit tests shard 1/4 … 4/4` 全 `success`；`Aggregate & assert test totals`、`Discover test classes`、`Rhino eval tests`、`Slow bench tests`、`Static gate`、`Classify changed paths` 全 `success`。
- Screenshot frames run `46204739414`：`completed` / `success`。
- Package：d0 提交无独立 Package 车道 run 记录（Package 由 Verify `workflow_run` 后置触发，被后续连推排队 / 顶替；Package 车道由 docs 继承提交 b7 复核，见 2.4）。
- 该提交作为代码树绿基线保留；其上 b7 / 57 / 615 / 2d / af58 仅 docs 或 test 改动，不改变 d0 主源码树。

### 2.4 `b7a2e9ded83dd615cc67ad52aa8e7ae5db9720b7` —— docs-only 口径同步

- 提交题：`docs(D16/N020): 第18类deity甲案代码接线口径同步（18类/46条/主链 d0b525b）`；15 份 docs，纯文档。
- Verify (unit tests) run `46205467396`：`completed` / `success`（docs-only 车道）；docs-only Lane summary `success`；Static gate `success`。
- Screenshot frames run `46205467370`：`completed` / `cancelled`（被后续 2d 顶替；cancelled 不计绿）。
- Package 车道：run `46205578347` `completed` / `cancelled`；run `46205537087` 落盘时点仍 `in_progress`（长构建排队执行，未出终态）。

### 2.5 `57d253c26a00105b2e4b2d507b70ae4d41893516` 与 `6150acca92c54dbb23584557f50f704bab8e7457` —— docs-only 留痕

- `57d253c`：回源报告追加 §六 七条骨架字段一致性核对，单文档 +26。
- `6150acc`：回源报告追加 §七 待核三条底本证据复核留痕，纯文档。
- 两份均无主源码 / 测试代码改动，随 docs 车道判定。

### 2.6 `2d887efaad2cf830581bf886190835a6b827012c` —— 后土双挂候选守护断言，测试编译红

- 提交题：`test(D16): 后土双挂候选守护断言——deity-08 别名与 deity-25 主名两条候选不被首条吞掉`；单测试文件 `RegistryEntityProviderTest.kt`，+16。
- Verify (unit tests) run `46205741917`：`completed` / `failure`。
  - Rhino eval tests job `141167949646`：`failure`。`> Task :app:compileAppDebugUnitTestKotlin FAILED`；编译错两条——`RegistryEntityProviderTest.kt:161:48 Unresolved reference 'query' on receiver of type 'String'`、`RegistryEntityProviderTest.kt:162:48` 同；`BUILD FAILED in 3m 8s`。
  - Slow bench tests job `141167949707`：`failure`。同一编译错两条 `e: …RegistryEntityProviderTest.kt:161:48` / `RegistryEntityProviderTest.kt:162:48`；`BUILD FAILED in 3m 10s`。
  - Discover test classes job `141167949591`：`failure`（同源测试编译挂，测试类发现阶段失败）。
  - 单测分片与 Aggregate 因编译未过被 `skipped`。
- Screenshot frames run `46205741845`：`completed` / `success`。
- Package 车道 run `46206180969`：`pending`（2d 时点历史快照；该 run 已被后续提交 superseded，不作结论）。
- 根因（代码 / 测试代理域，值守只读核对）：契约 `candidates` 类型为裸串 `List<String>`（`BubbleContractModels.kt:76`；`ArtifactFallback.kt:68` 注释明确 candidates 冻结为裸串、契约层不扩字段）。新断言误按 BubbleCandidate 对象字段写 `it.query.startsWith(...)` 与 `it.query == ...`，String 接收器上不存在 `query` 属性，故编译期 Unresolved reference。
  - 2d 提交版源码：`RegistryEntityProviderTest.kt:161` `content.candidates.any { it.query.startsWith("社神") }`；`RegistryEntityProviderTest.kt:162` `content.candidates.any { it.query == "后土" }`。

### 2.7 `af58a4252c89d45c79c310732d3aa31e1826d464` —— 测试编译红修复（最终 HEAD，三车道全绿）

- 提交题：`fix(D16): 后土候选测试 candidates 为 List<String>，改 startsWith/contains 修 Rhino 编译红`；单测试文件 +2 / -2。
- 修法落库 grep 核对：`RegistryEntityProviderTest.kt:161` 改为 `content.candidates.any { it.startsWith("社神") }`；`RegistryEntityProviderTest.kt:162` 改为 `content.candidates.contains("后土")`；误取的 `.query` 已移除。
- CI 终态：Verify run `46206302423` `completed` / `success`（四分片 `Unit tests shard 1/4 … 4/4` 全 `success`、`Aggregate & assert test totals` `success`、Discover / Rhino eval / Slow bench / Static gate / Classify 全 `success`）；Screenshot run `46206302420` `completed` / `success`；Package 车道 run `46206309349` `completed` / `success`（test-only 车道分流，Package lane summary 豁免通过）。
- Package lane summary 已按 test-only 豁免通过；本提交不复核打包链路。

## 三、本地门禁红项逐条归因（af58 基线，工作区在飞 docs）

- g14 ⑲ 锚点卡守卫（`check-anchor-card.py --strict`）：**PASS**。`docs/验收-D16甲案接线.md` 已挂锚点卡 `docs/锚点/D16-名物库.md`，文件真实存在；剩余 F-07 / A27 / C4 为次要提及，WARN 不判红。
- g55 永远找问题（`check-problem-finding.py`）：**PASS**。验收报告现行 1 份通过，9 条问题处置状态齐全，判红 0 份。
- g48 未推送报告回执（`check-unpushed-reports.py`）：**PASS**。早前一轮曾判 FAIL（指纹行格式不符 `docs/机制-xxx.md=<sha256 前 12 位>`、逐字引用 0 条）；落盘复核时 D 代理已补齐，本轮 1 份报告回执合规。
- g20 回执证据（`check-evidence.py --strict`，E1 命令证据 / E2 文件:行 / E3 实测结论标记）：**PASS**。
- g74 锚点规范化（`check-anchor-normalize.py`，audit 级，不挡 push）：验收报告 `docs/验收-D16甲案接线.md` 内 15 条裸行号 / 裸基名锚点未全路径化，分布于该报告第 30、31、34、35、36、42、43、48、49、50 行；具体源码裸基名与行号以 g74 扫描清单为准，本报告不复刻裸锚点。随 D 报告收口一并全路径化。
- g62 锚点行号（`check-anchor-line-numbers.py`，audit 级）：落盘时点未新增越界锚点；历史存量 SUSPECT（纯花括号收尾行 / 空白行等）仅提示，不影响 GATE 结论。
- g67 语料断言诚实性（`check-test-corpus-honesty.py --changed`）：**EMPTY**，本轮改动面无待检测试文件（空集不判 PASS，不记失败）。
- g69 CI 三同时（`check-ci-green.py`，audit 级）：**PASS**。af58 Verify run `46206302423` `success`、Screenshot run `46206302420` `success`、Package run `46206309349` `success`（test-only 豁免通过），三车道全 `success`；编译错 0、测试失败行 0。
- 工作区自盘：收口时点另有 `data_scripts/commit-scope-baseline.json` 与 8 份 docs（`交付-N020总索引.md`、`影响-D16第18类-接入面清点.md`、`清点-D16甲案17类残留-2026-11-29.md`、`组合验收矩阵.md`、`组装-层3域内组合入册.md`、`落文-规格切片/切片-27-国学宇宙观层.md`、`锚点/D16-名物库.md`、`问题清单.md`）在飞 dirty，验收报告 `docs/验收-D16甲案接线.md` 未跟踪；均归属在飞文档代理收口，值守未代为提交。

## 四、交接清单

- 交代码代理 `s_000KQYQkpgT`：
  - 2d 测试编译红已由 af58 修法落库（去 `it.query`，改 `it.startsWith` / `it.contains`）；af58 Verify 四分片 + Aggregate 已全绿闭环。若后续复红，按红单最小改动回修，不改 W1–W7 业务判据。
  - 验收报告 N1 留痕项：`system` 字段现为自由字符串，规格倾向 `DeitySystem` 枚举带显式 wire；待裁决回写，不阻断本次静态面。
- 交文档 / 验收代理 `s_000KQYQk5ok`：
  - g74 裸锚点 15 条全路径化（补到 `app/src/...` 完整路径；同文件续引行挂回路径；audit 级，不挡 push）。
  - 验收报告 CI 快照在 af58 终态后更新：现稿仍记 490ab99 / 2d 时点的 in_progress 结论，须按 af58 三车道终态改写总结论与复验条件。

## 五、收口结论与边界声明

- 值守未改 W1–W7 业务代码、未改主源码、未改种子表；未替验收报告补回执、补锚点或改写验收结论。
- 收口结论：af58 三车道全绿——Verify run `46206302423` `success`、Screenshot run `46206302420` `success`、Package run `46206309349` `success`（test-only 豁免通过）；锚点行号门禁 LINE-ANCHORS PASS，新增 OUTOFRANGE 0（922 份 / 48370 条）；全量 GATE 收口 PASS。
- 本报告随收口提交，只 `add` 本文件 `docs/值守-D16甲案CI与门禁.md`，不夹带 B / D 代理在飞的 docs 与 src 路径；工作区其余 dirty 文件归对应代理自行收口。
- 遗留待办（不阻断本次 GATE）：验收报告 `docs/验收-D16甲案接线.md` 的 CI 快照仍记 490ab99 / 2d 时点结论，待 D 代理按 af58 三绿终态改写；g74 裸锚点 15 条 audit 项随 D 报告收口全路径化。
