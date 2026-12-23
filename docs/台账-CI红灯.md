# 台账 · CI 红灯（2026-12-03 新开）

> **当前快照（2026-12-04 00:26）**：HEAD `f545f19d`（`wip/q549-q553-20261129`，00:07:50，本地与远端一致）；CI = **红**（q549 连续 `feat(core/layout)` 提交全被判非码变、Core 全跳，静态门禁固定判红 2 份文档；B-c2 `47143573664` 首次真编译后收全 599 条单测失败（394+49+35+65+56），run failure；当日真绿 0）。

> **为什么开这本**：用户 2026-12-03 口令「你去看着云端github正在进行的编译ci有红就新开一门台账记下来」。此前红点散在 `docs/台账-CI红率.md`（自动统计比例）、`docs/台账-CI红因归口.md`（只归 compile 类机检）和各棒回执里，没有一本按「一次红 = 一条可回源记录」逐条闭环的账；本本补这个口。
> **登记口径**：每条必须可回源——`run id` + `head sha` + 分支 + 失败 job + 首错原文（文件:行）。状态只允许四种：`OPEN` 未修 / `已转绿`（附真绿 run id）/ `假绿`（测试被跳过，不算绿）/ `作废`（取消或人为放弃，附理由）。
> **「真绿」判据**（F1「CI 绿含单测全绿」的机械落地）：`Core unit tests` 或 `Unit tests shard` 实际运行且 `success`；`Lane summary` 绿但测试全 `skipped` 一律记「假绿」，不得写成「CI 绿」。**为什么**：A 段的码变白名单不含 `core/`（见 M-01），纯 core 提交会被判 docs-only 而全跳测试——这种「绿」没有编译过任何一行 core 代码。
> **刷新**：GitHub Actions API（`GET /repos/bqdlz676/legado/actions/runs`，token 在 `~/.git-credentials`；`gh` 未登录时以 `GH_TOKEN` 注入）。每次 CI 终态变化追加/改状态，转绿必须回填真绿 run id，不许只写「已修」。

## 一、当前未闭（OPEN）

### R-01 ｜ core 源集编译红（根因族，A/B 两支共因）｜ OPEN

- **代表 run**：`47044332240` ｜ `wip/q549-q553-20261129` ｜ `1d658f1c` ｜ 2026-12-03 13:40 起跑，13:46 终态 **failure**。Core / Discover / Slow bench / Rhino / AndroidTest 五个代码 job 全 failure；Static gate 本身 success（static 无红，红全在编译面）。
- **失败 job**：Core unit tests (pure JVM)、Discover test classes、Slow bench、Rhino eval、AndroidTest compile；Unit tests shard 4× 被前置编译挡掉（skipped）。
- **首错（级联首屏，不是根因）**：`core/src/main/java/io/legado/app/core/annotate/AnnotationThread.kt:205:47 Cannot infer type for type parameter 'K'. Specify it explicitly.`（同屏 `205:63 Unresolved reference 'id' on receiver of type 'String'`）。
- **根因（9 条语法/可见性前置，逐条回源）**：
  - `core/.../data/parse/TsvTable.kt:161:1 Syntax error: Unclosed comment.`
  - `core/.../provider/entity/EntityCategory.kt:107:1 Syntax error: Unclosed comment.`
  - `core/.../render/ProsodyRenderSegment.kt:268:19 Syntax error: Expecting an element.`（同行 `Expecting '->'`）
  - `core/.../sky/CelestialCoordinateSolver.kt:347:1 Syntax error: Unclosed comment.`
  - `core/.../topic/satellite/SatelliteOrbit.kt:90:78` 与 `155:46 / 156:58`：`Cannot access 'val E_MAX / TWO_PI: Double': it is private in 'SatelliteOrbitMath'.`
- **定性**：`docs/机制-总控必读.md` §6 级 1 的教科书案例——一条词法错伪装成上百条 `Unresolved reference`。本 run 的 Core job 共 746 条错误，其中语法/可见性只有 9 条，其余全部是级联。
- **12-03 截至 13:50 总账**：Verify 共 113 条——Core 真跑 **72 条，全 failure**；success 31 条全 skipped（假绿）；cancelled 10 条；**真绿 0 条**。
- **12-03 14:00–12-04 00:00 补账**：Verify 共 120 条——failure 91、success 23（全 skipped 假绿）、cancelled 4、在飞 2；**真绿 0**。q549 夜空红多为「core 提交被跳 + 静态门禁 2 份文档红」，与 R-01 编译根因分开记（见 R-05）。
- **今日同族红（本次回扫明细，12 条，按时间）**：
  - `47014978285` ｜ 14ce62f9 ｜ 09:51
  - `47022851623` ｜ 8eb6bb3d ｜ 10:49
  - `47026545175` ｜ 97b3e97b ｜ 11:17
  - `47027748271` ｜ 4b340ba2 ｜ 11:27
  - `47031422231` ｜ ca6e12e1 ｜ 11:56
  - `47031886770` ｜ f05cb867 ｜ 11:59
  - `47034148097` ｜ e9c09e8c ｜ 12:17
  - `47034526318` ｜ 24a1e678 ｜ 12:20
  - `47037311417` ｜ fd53ae7a ｜ 12:43
  - `47037799330` ｜ eb951d3a ｜ 12:47
  - `47042911950` ｜ 2977f8e3 ｜ 13:29（B 线，见 R-02）
  - `47044332240` ｜ 1d658f1c ｜ 13:40（当日最后一条，13:46 failure）
- **更早同日红（00:00–09:29）**：另有 60 条同族红（首条 `46921610072` / f72e1251 / 00:00；抽检其 Core 日志同为 `ProsodyRenderSegment.kt:268` + `CelestialCoordinateSolver.kt:347` + `AnnotationThread.kt:205` 级联），未逐条展开；回源窗口 `created=2026-12-02T16:00Z..2026-12-03T01:29Z`。
- **状态**：OPEN。今日 0 次真绿，所以上面这些红没有一条真正关上（含 R-03）；后一条只是「覆盖前一条的提交」，不是「修好前一条」。

### R-02 ｜ B 线导入路径 + 静态门禁红 ｜ `wip/b-20261202` ｜ OPEN

- **run**：`47042911950` ｜ `2977f8e3` ｜ 2026-12-03 13:29 ｜ conclusion=failure。
- **首错**：`core/.../annotate/AnchorDriftCorrector.kt:3:53 Unresolved reference 'Aligned'`（同文件 `:13:53 Unresolved reference 'Rejected'`）。
- **根因**：`Aligned` / `Rejected` 实际嵌在 `AnchorDriftState.DriftState` 内（`AnchorDriftState.kt` 94/102/113 行），本文件按 `AnchorDriftState.Aligned` 直接导入，少一层 `DriftState`。同 run 另有 `ProsodyRenderSegment.kt:268`、`CelestialCoordinateSolver.kt:347` 同族语法错（与 A 线共因）。
- **独立第二条红（Static gate）**：`docs/复盘-N020门禁红项.md` 缺「新发现问题」小节（`PROBLEM-FINDING: FAIL（判红 1 份 / 现行通过 293 / 历史豁免 10）`）。B 分支该文件停在补节前版本；A 线 HEAD 已有该节（188 行）。
- **状态**：OPEN。A 段口径下 B 线红不阻断 A 线写码，但按用户 2026-12-03 令照登，不许不记。
- **同 sha 的两次 cancelled**：`47042798765`、`47042838150`（13:28，被后续 run 顶掉），记作作废，不另立条目。

### R-03 ｜ B 线修红提交的验证 run ｜ `wip/b-20261202` ｜ 红

- **run**：`47045596269` ｜ `80649d48` ｜ 2026-12-03 13:51 起跑，13:54 终态 **failure**：Core / Discover / Slow bench / Rhino / AndroidTest / Static gate 全 failure。
- **提交**：`fix(ci): 修首轮云端CI红项——语法坏件4处、状态类型import层级31处、Contract限定45行、无效kotlin.math导入10条`（13:50:45）。这是对 R-01/R-02 根因族的正面修复，但**只修了一半**。
- **仍红（Core / Rhino）**：`AnchorDriftCorrector.kt:3:53 Unresolved reference 'Aligned'`（只把 `Rejected` 改成 `DriftState.Rejected`，`Aligned` 仍是 `AnchorDriftState.Aligned`，漏改）；`AnchorShiftCorrector.kt:4:53 Unresolved reference 'Delete'`（同类嵌套层级漏改）。`Task :core:compileDebugKotlin FAILED`。
- **仍红（Static gate，独立）**：`Builtin catalog row-level gate` 崩——`data_scripts/astro_check_catalog.py:201` `KeyError: 'asterismCode'`；成员表实际表头是 `asterismId`（`app/src/main/assets/astro/asterism_members.csv` 第 1 行），脚本按 `asterismCode` 取，字段名不匹配。
- **状态**：红。这次修红不完整，R-01/R-02 不能关；等下一笔修红提交再验。

### R-04 ｜ C2 首跑：编译首次真过，单测真红 ｜ `wip/b-c2-wf-1203` ｜ OPEN

- **run**：`47143573664` ｜ `b5cb447a` ｜ 2026-12-03 23:51 → 2026-12-04 00:2x **failure**（全 job 收齐）。
- **意义**：这是多日来第一个「真编译通道」——Rhino / AndroidTest / Slow bench / Discover 四个 job **success**，说明 core 编译本身已过；不再是 R-01 那种词法级联。
- **真红（测试级，已收全）**：Core unit tests `394 failed`；Unit tests shard 1/4 `49 failed`（`ArtifactSuggestContractTest`、`ErrataCollationTest`、`PersonDisambiguatorTest` 等）；shard 2/4 `35 failed`（`SyncConflictJudgerTest.kt:49`、`WidgetSnapResolverTest.kt:86`、`ArtifactAliasMergeTest` 等）；shard 3/4 `65 failed`（`ArtifactEntryAssemblerTest` 等，AssertionError/ClassCastException 于测试行）；shard 4/4 `56 failed`（`InkStrokeSessionMachineTest` 等）。**合计 599 条失败，跨 Artifact/Errata/人物消歧/墨迹多个域，非单点编译级联**。
- **Static gate**：`astro_check_catalog.py:201` `KeyError: 'asterismCode'`（同 R-03，成员表列名是 `asterismId`）。
- **状态**：OPEN（真红，测试级；编译级已过，归 C2 全量验收闸的欠账）。

### R-05 ｜ q549 静态门禁 2 份文档红 + core 全跳 ｜ OPEN

- **run**：`47146138475`（`e02428f3`，00:04→00:05 failure）、`47146441540`（`f573ca77`，00:05→failure）、`47146656459`（`b4488725`，00:06 起跑，在飞）、`47146913265`（`f545f19d`，00:07 pending）；前夜同型 `47143997172`（`355d1452`）。
- **红（Static gate）**：`FAIL（判红 2 份）`——`docs/修复-CI红-803错-20261203.md`、`docs/修复-CI红-第二轮-20261203.md` 均缺「新发现问题」小节（F8 体例）。
- **同 run 的 core 状态**：Core / Discover / Shard 全 skipped——`e02428f3`、`f573ca77`、`b4488725`、`f545f19d` 全是 `feat(core/layout...)`，`core/` 不在码变白名单（M-01），又一次「真码变被跳过」。
- **状态**：OPEN（文档补节即可关；但 core 编译仍未验，M-01 未修前 q549 永远出不了真绿）。
- **状态**：OPEN（文档补节即可关；但 core 编译仍未验，M-01 未修前 q549 永远出不了真绿）。

## 二、假绿清单（本次回扫明细 17 条；今日共 31 条 success 全为 skipped）

> 为什么单列：这些 run 会被 `gh run list` 显示成 success，最容易被下一棒当成「CI 绿」。按 F1「含单测全绿」判据，它们一条 core 代码都没编译。**今日真绿 = 0。** 下面只列本次回扫的 17 条，全量 31 条以 API 窗口为准。

- `47043883292` ｜ dcb24ce3 ｜ 13:37 ｜ feat(core)
- `47041125601` ｜ e1116a82 ｜ 13:14 ｜ feat(core)
- `47039617799` ｜ 882cd416 ｜ 13:02 ｜ docs(pack)
- `47037043571` ｜ abe67194 ｜ 12:40 ｜ docs(queue)
- `47036627364` ｜ 0bfcb564 ｜ 12:37 ｜ docs(queue)
- `47036270178` ｜ 0a6ee93c ｜ 12:34 ｜ docs(queue)
- `47034728836` ｜ ea12ff76 ｜ 12:22 ｜ feat(core)
- `47031066525` ｜ 2e2a37e5 ｜ 11:53 ｜ feat(core)
- `47027482898` ｜ d61876b6 ｜ 11:25 ｜ feat(core)
- `47026020591` ｜ 59613b3d ｜ 11:13 ｜ feat(core)
- `47022614913` ｜ 865cf006 ｜ 10:48 ｜ feat(core)
- `47022401148` ｜ 0d079a22 ｜ 10:46 ｜ feat(core)
- `47021894594` ｜ 63ec3dfc ｜ 10:42 ｜ feat(core)
- `47019296337` ｜ eb5b61e3 ｜ 10:23 ｜ feat(core)
- `47014404672` ｜ c3db9d4f ｜ 09:47 ｜ feat(core)
- `47013212647` ｜ 2f9598f0 ｜ 09:38 ｜ feat(core)
- `47012035107` ｜ e37cf6e1 ｜ 09:29 ｜ feat(core)

（今日 13 个 `feat(core)` 提交，对应 run 的 Core / Discover / Shard 全部 skipped，从未在云端编译过；这是 M-01 的直接后果。）

## 三、机制漏洞（新发现，按 F8 登记）

### M-01 ｜ `core/` 不在 CI 码变白名单 → 纯 core 提交全跳测试

- 证据：`.github/workflows/verify.yml` 的 `CODE_PREFIXES = ('app/', 'modules/', 'screenshot/', 'third_party/', 'gradle/', 'buildSrc/', '.github/')`，无 `core/`；`package.yml` 同列表、注释写明「与 verify.yml 逐字对齐」，也无 `core/`。而 `settings.gradle` 第 70 行 `include ':core'`。
- 实测：`47043883292`（dcb24ce3 feat(core)）、`47041125601`（e1116a82 feat(core)）等 13 个 feat(core) run 全部 skipped；`47044332240`（1d658f1c 改了 `app/src/main/assets/` 命中 `app/`）才真跑 core，一跑就红 746 条。
- 影响：A 段新写的 core 内核全部处在「从未编译」状态，红只在 data 提交碰 `app/` 时才爆；谁把 skipped 的 success 当绿，谁就会误判可交。这是比单次红更贵的机制漏洞。
- 处置建议（最小改动）：`verify.yml` / `package.yml` 两处 `CODE_PREFIXES` 各加 `'core/'`（必须同批改，二者注释要求逐字对齐）；改后手动 `workflow_dispatch` 一次取证，再关 R-01。

### M-02 ｜ 「success」与「绿」混用

- 现状：`Lane summary (docs-only / scripts-only gate)` success 只代表「按设计跳过」，不代表编译通过。
- 处置建议：状态页/汇报引用 CI 时必须写三态——`真绿（run id + Core/Shard success）` / `假绿（skipped，不算）` / `红（run id）`；本台账第二节即假绿白名单。

## 四、看护方式（本台账怎么续）

- 判红只看三样：run id、失败 job、首条 `e: file://` 或 `FAILED` 原文；不看百分比、不看「大部分绿」。
- 转绿只认真跑：`Core unit tests` 或 `Unit tests shard` 实际执行且 success，回填 run id；只改状态不补证据的，视为没关。
- 新红进来先查是否同族（同文件同首错），同族并到 R-01 的 run 流水，不重复立项；异族另起 R-0x。
