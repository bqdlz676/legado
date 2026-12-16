# wip/DOCALIGN 交付报告 · 落文规格侧三处口径卫生回写

> 基线：worktree `scratch/wt-docalign`，分支 `wip/DOCALIGN`，基底 commit `43ebc9abd8c7e6710a385e81419e880786f89b12`。
> 范围：只改 docs 切片/索引与本报告；未动任何 `.kt`，未跑本地编译。

## 0. 两布尔

- HEAD commit：本提交 sha 见调度回复（提交对象内含本报告，哈希自指不可自填；父提交 `43ebc9abd8c7e6710a385e81419e880786f89b12`）。
- CI：**未复核**。本次为 docs-only 改动，未跑云端 CI；本地按红线禁 gradle/kotlinc。

## 1. 三处改动（前后逐字）

### 1.1 作者色 / 字号 —— `docs/落文-规格切片/切片-10-书架页.md`

代码事实（HEAD `43ebc9abd` 核对）：
- `ShelfBookCard.kt:527`：`color = ShelfTokens.stoneBlue`；`ShelfTokens.kt:33` 注释「石青 #3A6B66（裁定 §二.2 书架卡作者行色；转发单源 STONE_BLUE）」。
- 字号 `ShelfParams.AUTHOR_FONT_SIZE_SP = 11.0`（`ShelfParams.kt:61`）。
- 切片原文「云灰色 11sp」中，字号 11sp 与实现一致；颜色冲突按裁定 §二.2 以石青为准。

改动前（原 line 9 右栏）：
```
│  杜预 注 · 孔颖达 疏      │       │  云灰色 11sp
```
改动后：
```
│  杜预 注 · 孔颖达 疏      │       │  石青 11sp（裁定 §二.2；原文「云灰」旧口径存证）
```
文件末尾补口径回写注：
> 口径回写：作者行颜色/字号以裁定 §二.2 与代码现状为准——11sp 石青 #3A6B66（`ShelfBookCard.kt:521` → `ShelfTokens.stoneBlue` → `ComponentPalette.STONE_BLUE`；字号 `ShelfParams.AUTHOR_FONT_SIZE_SP = 11.0`）；切片原文「云灰色 11sp」为旧口径存证，不再作为比对基准（依据摸排 §6.5 第 1 条、§6.1 ShelfBookCard.kt 条目）。

依据：摸排 §6.5 第 1 条、§6.1 `ShelfBookCard.kt` 条目。其余行未动。

### 1.2 音效项数 —— `docs/落文-规格切片/切片-23-全App音效.md` + `docs/落文-模块契约索引.md`

代码事实（HEAD `43ebc9abd` 核对）：
- `SfxAssetRegistry.kt`：14 条目 = 12 `silent = false` + 2 `silent = true`（`SFX_BUBBLE_DISMISS`、`SFX_MAGNIFIER_DISMISS`）。
- `SfxAssetKeys.kt`：`PLAYABLE` 12 键 + `SILENT` 2 键；`ALL = PLAYABLE + SILENT`（14 项）。
- 切片触发表 14 行（`:15`–`:28`），第 4 / 第 8 行（`:18`/`:22`）为无声项；时长列 14 档（含两档 0）。

切片-23 验收判据 1 改动前：
```
1. 13 项逐个可达 + 时长上限（20/80+40/60+30/0/100/80/50/0/15/80/30/40/120/50ms ±20%）；
```
改动后：
```
1. 14 项登记 = 12 可播 + 2 无声（气泡消失、放大镜消失）逐个可达 + 时长上限（20/80+40/60+30/0/100/80/50/0/15/80/30/40/120/50ms ±20%）；口径回写：项数钉为「12 可播 + 2 无声（14 项登记）」，旧散文「13 项」作废（依据摸排 §6.5 第 2 条、§4.2；代码 `SfxAssetRegistry.kt` 14 行 = 12 `silent=false` + 2 `silent=true`，`SfxAssetKeys.kt` `PLAYABLE` 12 + `SILENT` 2）；
```

契约索引 D27 行（原 `:222`）改动前：
```
13 项轻音效（气泡消失/放大镜消失两项明确无声）；自编 MIDI + 公版采样总包 <2MB
```
改动后：
```
14 项登记 = 12 可播 + 2 无声（气泡消失/放大镜消失两项明确无声）；口径回写：项数钉为「12 可播 + 2 无声（14 项登记）」，旧散文「13 项」作废（依据摸排 §6.5 第 2 条、§4.2）；自编 MIDI + 公版采样总包 <2MB
```
契约索引 v2.18 变更日志（原 `:33`）句内同步对齐：`13 项音效` → `14 项登记 = 12 可播 + 2 无声（口径回写：旧散文「13 项」作废，依据摸排 §6.5 第 2 条）`；日志框架未改写。

依据：摸排 §6.5 第 2 条、§4.2。切片内其余项数相关表述（<2MB 包体、preload 12 键）与实现一致，未动。

### 1.3 四渡赤水命名 —— `docs/落文-规格切片/落文-原文-06-四渡赤水引擎.md` + `docs/落文-原文/落文-原文-06-四渡赤水引擎.md`（两份 HEAD 逐字节一致，已同步）

代码事实（HEAD `43ebc9abd` 核对）：
- app 引擎栈：`help/sim/` 7 件（SimEngine / Pathfinder / EventTrigger / IntentResolver / CombatResolver / MoraleSystem / TerrainAnalyzer）；`ui/map/crossing/engine/` 9 件（CampaignController / CampaignJsonParser / CombatResolver / DemoCampaigns / IntentResolver / MoraleSystem / Pathfinder / TriggerEngine / VictoryChecker）；`crossing/terrain/` 7 件。
- core 契约层：`core/campaign/` 38 件主源纯规则件（不含 `/test/`）。
- 原型 Node.js 目录树（`luowen-engine/`）已按 `docs/立项-冲突裁决.md:97` 作废：取 Kotlin 原生引擎，本包不引入 Node 运行时。

处理方式（二选一取「同文件补对照表」，理由见下）：
1. 在 Node 树前补作废原型留痕注；
2. 文末新增「规格点名 ↔ 实际类名对照表」，按职责对齐 HEAD 实际类名。

对照表行（路径前缀：app 引擎栈相对 `app/src/main/java/io/legado/app/`，core 契约相对 `core/src/main/java/io/legado/app/core/`）：

| 规格职责 | 原型点名 | 实际类名 | 层 |
|---|---|---|---|
| 回合主循环 / 门面 | `SimEngine.js` | `help/sim/SimEngine.kt`；`ui/map/crossing/engine/CampaignController.kt` | app 引擎栈 |
| 地形分析 | `TerrainAnalyzer.js` | `help/sim/TerrainAnalyzer.kt`；`crossing/terrain/TerrainMap.kt` + `TerrainCost.kt`；`core/campaign/FlankSightContract.kt` | app + core |
| A* 寻路 | `Pathfinder.js` / `Pathfinder` | `help/sim/Pathfinder.kt`；`crossing/engine/Pathfinder.kt`；`core/campaign/MarchRouteContract.kt` | app + core |
| 规则意图裁决 | `IntentResolver.js` | `help/sim/IntentResolver.kt`；`crossing/engine/IntentResolver.kt` | app 引擎栈 |
| 兰彻斯特结算 | `CombatResolver.js` | `help/sim/CombatResolver.kt`；`crossing/engine/CombatResolver.kt`；`core/campaign/DuelAdjudication.kt` | app + core |
| 士气 / 疲劳 / 补给 | `MoraleSystem.js` | `help/sim/MoraleSystem.kt`；`crossing/engine/MoraleSystem.kt`；`core/campaign/SupplyLineContract.kt` | app + core |
| 胜利条件判定 | `VictoryChecker` | `crossing/engine/VictoryChecker.kt`；`core/campaign/DefendHoldContract.kt` + `TurnAdvanceContract.kt` | app + core |
| 事件触发 | `EventTrigger` | `help/sim/EventTrigger.kt`；`crossing/engine/TriggerEngine.kt` | app 引擎栈 |
| 情报更新 | 散文「情报更新」 | `core/campaign/ScoutIntelContract.kt` | core 契约 |
| 补给调度 / 合兵 / 打援 | 军队与补给编排 | `SupplyDispatchContract.kt`；`CoalitionMarch.kt`；`SiegeReliefContract.kt` | core 契约 |
| 天候路况速度 | 移动规则 | `core/campaign/WeatherRoadwaySpeedContract.kt` | core 契约 |
| 战果 / 回放 / 战报 | 复盘回放 | `BattleOutcomeSummary.kt`；`BattleReplayTimeline.kt`；`BattleReportComposer.kt` | core 契约 |
| 双模式裁决 | 切片-20 模式分流 | `core/campaign/CampaignModeArbiter.kt` | core 契约 |

选对照表而非纯改措辞的理由：切片本身内嵌代码结构树，后续守卫/验收按组件名 grep 时，对照表把「职责 ↔ 实际类名」钉死在同一文件内，可直接掐掉反复报的同名假缺口；纯改措辞不留回源锚点。按摸排 §6.5 第 3 条：不改类名、不加别名层。

## 2. 二阶三阶：测试依赖排查结论

- 测试不解析 docs 切片：`app/src/test`、`core/src/test` 内无任何打开 `docs/` 路径的代码；测试加载的 `.md` 全部是 `app/src/main/assets/` 下帮助页 / 更新日志，与本次改动无关。
- 切片-10 关键词「云灰色 11sp / 石青」：测试命中均引用 `ComponentPalette.STONE_BLUE` token 与色名表，不读切片散文；`ShelfParamsTest.kt:78` 已存「裁定 §二.2：作者行石青 STONE_BLUE（旧口径云灰已废）」。
- 切片-23 关键词「13 项」：唯一测试命中 `BookInfoComposeScreenTest.kt:76` 是 15 项清单，与 D27 音效无关。
- 引擎类名 `Pathfinder` / `VictoryChecker` / `EventTrigger` / `TriggerEngine`：测试按代码符号引用；对照表沿用同名实类，无字符串/正则失配。
- 结论：本次 docs 文字改动不会导致既有守卫单测失配。

## 3. 未闭合项 / 留人裁

1. **摸排口径偏差待复核**：§6.5 第 3 条称「三词全树零命中」，实测 app 侧 `help/sim/Pathfinder.kt`、`help/sim/EventTrigger.kt`、`crossing/engine/VictoryChecker.kt` 均存在；「零命中」仅成立于 `core/campaign/` 树。已按裁定不改类名、不加别名层；此表述偏差请裁决层复核是否修订摸排原文。
2. **历史 docs 残留「13 项」未改**：`台账-19立项现状-2026-11-28.md`、`复核-清单D区现状-2026-11-29.md`、`审计-红项与源码对账-2026-11-27.md`、`巡检-规格流入.md`、`清单-功能层全覆盖-2026-11-30.md`、`全部规则清单.md` F-34、`口径冻结-2026-11-24-15点后.md` F-34、`实现-D27音效-2026-11-30.md`、`复核-视觉与功能项目区分-2026-11-30.md`、`清点-逐包总览-20261206.md`、`清点/core·host-sfxqueue.md`、`索引-机制.md`、`落文-对话流水-2026-11-27.md` 均为历史快照 / 台账留痕；按 §4.6 比对锚在登记册 61 条 + 切片 33 份，本单未动。如需全仓统一口径，另派单清扫。
3. **勿混域**：`core/host/sfxqueue` 的 `SfxKind` 13 项枚举属 W386 音效队列域，与 D27 注册表 14 项不是同一清单，守卫比对时勿互相套用。
4. **双栈归并挂账 D24**：`help/sim/` 与 `ui/map/crossing/engine/` 双栈并存（见 `docs/修复-B12-火攻风温-复审.md:19`），对照表不裁决双栈归属；归并动作另单处理。
5. **变更日志留痕**：契约索引 `:33` 为 v2.18 历史变更记录，本次仅句内加注对齐口径，未改写日志框架与日期。

## 4. 约束自检

- R1 未本地编译（无 gradle/kotlinc/javac 调用）。
- R2 push 前已 `git ls-remote origin wip/DOCALIGN` 对账，远端无同名分支。
- R3 仅一次 `git push origin HEAD:wip/DOCALIGN`；未用 `reset --hard/--mixed`；未动主仓 index。
- R4 改动文件仅 docs 五件 + 本报告（见下）。
- R5 无 UI 改动，不涉及空态 / insets。
- R7 仅 `git add <精确文件路径>`，未用 `git add -A`。
- R8 提交挂起先 `GIT_OPTIONAL_LOCKS=0`；若仍挂起走 write-tree → commit-tree -p HEAD → update-ref。
- R9 两布尔见 §0；CI 未复核。
- R10 原文与代码冲突以摸排 §6.5 裁定建议为准；摸排与代码事实不符处已在 §3.1 留人裁，未静改。

## 5. 改动文件清单

- `docs/落文-规格切片/切片-10-书架页.md`
- `docs/落文-规格切片/切片-23-全App音效.md`
- `docs/落文-规格切片/落文-原文-06-四渡赤水引擎.md`
- `docs/落文-原文/落文-原文-06-四渡赤水引擎.md`
- `docs/落文-模块契约索引.md`
- `wip-DOCALIGN-交付.md`（本报告）
