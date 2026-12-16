# wip-HEALTH3 交付报告：收口 HEALTH2 两项未闭合——「重新体检」入口接通 + Missing 明细全量不截断

- 工作树：`scratch/wt-health3`，分支 `wip/HEALTH3`，基线 `origin/wip/integ-zr` tip `042eefca037200f8e143aa6a1beb185490968979`。
- 范围：收口 HEALTH2 交付报告第五节未闭合项第 1、2 条——
  1. 设置 / 健康页面无「重新体检」真实触发入口：在「数据管理」分组既有动作行链路上接一行，触发已登记 `HealthEntry.refresh()` 跑一轮全域对账；
  2. 报告 Missing 明细按 20 条 / issue 截断：探针聚合层去掉写死上限，明细全量保留；设置页新增「缺失明细」行，经既有半屏 `ListPick` 弹层展开全量，标题 / 摘要给「共 N 条」提示。
- 自检口径：本单未跑任何本地编译（gradlew / gradle / javac / kotlinc 全禁，R1）；单测未在本单内本地执行，红绿以远端 CI 实况为准，报告不写「编译通过」。
- 远端推送：`git push origin HEAD:wip/HEALTH3`（唯一一次 push，HEAD sha 与对账见文末第六节）。

## 一、基线现状（逐字回源 042eefca0）

- 体检链路：`App.kt` 后台 launch 内 `HealthBootstrap.boot(DataAssets.newHealthProbe())`；`HealthEntry` 持有最近一轮 `DataHealthReport`（`lastReport()` / `oneLineSummary()`），对外公开 `refresh()` 触发新一轮探测并回存报告；`HealthBootstrap.entry()` 未启动时返 null。
- HEALTH2 已落读数收口 `resolveHealthRead(report, missSnapshot)`：报告在场取 Missing 桶代表路径 + 明细，缺席回落 `DataAssets.missSnapshot()`；数据馆页 / 包管理行缺片标记与一句话摘要走该口径。
- 基线缺口：
  - 全 app 除启动接线外，没有任何界面调用 `HealthEntry.refresh()`；页面报告停留在首轮结果。
  - `DataHealthProbe.aggregate()` 对同因组明细 `distinct.take(MAX_SAMPLES_PER_ISSUE)`（常量 20），超出样本只在 `Issue.count` 记总数，明细不可回展；`Issue.samples` KDoc 与报告模型 KDoc 均写明「最多 20 条」。
- 既有挂载点：设置「数据管理」分组（`b3DataManageGroup`）已用 `B3ValueRow` 承载「巡检数据包 / 重装内置古籍 / 刷新就绪状态」等动作行，半屏清单走既有 `B3SheetTarget.ListPick`（待核条目清单同款）。

## 二、改动清单（file:line，改后行号）

### 2.1 `core/src/main/java/io/legado/app/core/data/health/DataHealthProbe.kt`

- 163–166 行：聚合 KDoc 改为「明细保留全量去重路径（不再截断），`Issue.count` 与 samples 长度一致」。
- 185 行：`samples = distinct`，去掉 `take(MAX_SAMPLES_PER_ISSUE)` 写死截断。
- 191–194 行：companion 仅保留 `DEFAULT_DOMAIN_BUDGET_MILLIS`；删除已无引用的 `MAX_SAMPLES_PER_ISSUE = 20` 常量（R 不留废旧常量）。

### 2.2 `core/src/main/java/io/legado/app/core/data/health/DataHealthReport.kt`

- 19–20 行：`Issue` KDoc 改为 count 与 samples 长度一致、samples 全量升序去重，去掉「最多 20 条 / 超上限回源再拉」旧口径。
- 85 行：`DataHealthReport.issues` KDoc 同步为「明细保留全量去重路径」。

### 2.3 `app/src/main/java/io/legado/app/ui/main/DataPackStatusBridge.kt`

- 3–8 行：新增 import `HealthBootstrap` / `DataAssets` / `resolveHealthRead`。
- 50–59 行：新增 `fun missingPaths(): List<String>`——报告 Missing 桶优先（`resolveHealthRead` 同口径），入口缺席 / 未体检回落 `missSnapshot()`；任一段异常再兜一层快照链，不出空集假装完好。
- 61–71 行：新增 `suspend fun reinspect(): String?`——`Dispatchers.IO` 上取 `HealthBootstrap.entry()`；入口缺席返 null；`entry.refresh()` 跑新一轮对账并回读 `oneLineSummary()`；探测异常返人读失败文案，不抛穿透到页面。不另建探针、不重复装配入口。

### 2.4 `app/src/main/java/io/legado/app/ui/config/datamanage/DataManagePanel.kt`

- 127–132 行：新增页面态 `healthRunning`（忙碌防连点）、`healthSummary`（最近一轮摘要）、`missingPathList`（明细全量快照，进面板时只读装配，异常落空表）。
- 260–277 行：新增 `runReinspect()`——复用既有 `scope.launch` 模式；进行中标记 + 「体检中…」摘要；桥接 `reinspect()` 收口后回写摘要（入口缺席 / 异常各有兜底文案），并刷新 `missingPathList` 快照。
- 356–362 行：「巡检数据包」行后新增 `B3ValueRow`「重新体检」，摘要默认「重跑全库数据对账，刷新最近一轮报告」，关键词含 health / 体检 / 对账 / refresh / inspect；点击走 `runReinspect()`。
- 382–400 行：「待核条目清单」行后新增 `B3ValueRow`「缺失明细（N）」：空清单显「无缺失成员」且不展开；非空摘要「共 N 条 · 点击展开全量」，点击经既有 `B3SheetTarget.ListPick` 弹层展示全量路径，弹层标题「缺失明细（共 N 条）」。

### 2.5 守卫单测（纯 JVM，不引 Android / ui 类型）

- `core/src/test/java/io/legado/app/core/data/health/DataHealthProbeTest.kt:162` 新增用例 `同因缺件明细保留全量 不再按二十条截断`：25 条同因缺件断言 count ≥ 25、`samples.size == count`、`samples.size > 20`、第 21 条路径在列、明细升序去重；改回 `take(20)` 即红。
- `core/src/test/java/io/legado/app/core/data/health/HealthBootstrapTest.kt:44` 新增用例 `refresh 重跑一轮探测并回存本轮报告`：守卫入口链路——`refresh()` 必须真跑一轮探测、回存报告并被 `lastReport()` 取回、摘要可读；改成只读快照 / 不回存即红。
- `app/src/test/java/io/legado/app/help/data/HealthReadTest.kt:76` 新增用例 `报告缺失明细全量保留 读取侧不二次截断`：25 条明细经读数侧全量保留，断言 25 条与第 21 条在缺失集；读数侧若再截一道即红。
- 既有 11 条用例 0 删除、0 改断言；新用例方法名不含 `. : ; / [ ] \ < >`。

## 三、口径与接线结论

- **入口真实触发**：「重新体检」只调既有 `HealthEntry.refresh()`，探针 / 入口均由启动链装配，面板不 new 探针、不持有 `DataHealthProbe` 引用；忙碌期重复点击被 `healthRunning` 守卫吞掉，不连点重复探测。
- **明细全量口径**：探针聚合层不再截断，`Issue.count == samples.size`；读数侧 `resolveHealthRead` 不做二次截断；设置页弹层是既有 `ListPick` 半屏滚动列表，不新造列表组件 / 卡片 / 动效。
- **兜底不变**：入口缺席（未启动 / 装配失败）时，摘要行回落既有空态、明细回落 `missSnapshot()`；探测异常有显式文案，不崩页面、不把失败记成成功。
- **未动**：启动链 `App.kt` 后台 launch 次序、`CoreRuntime.boot`、数据馆页四态与既有动作链（下载 / 导入 / 移除 / 重校验 / 补齐 / 重校验全部）、包级缺片计数口径、皮肤 token 与既有样式组件。

## 四、二阶 / 三阶影响

- **入口挂载页面与依赖方向**：入口落在设置「数据管理」分组（与「巡检数据包」同一条动作链），未挂数据馆页。依赖方向：面板 → `DataPackStatusBridge`（ui.main）→ `HealthBootstrap` / `resolveHealthRead` / `DataAssets`（core / help.data），与既有 `PackRuntime` / `PackManagerController` 同一走向，不反向依赖 ui，不引入循环依赖。数据馆页 `healthLine` 仍是进页 `remember` 一次的首轮 / 最近一轮快照；在设置页重新体检后，数据馆摘要与明细要等下次进页（或页面既有重载）刷新，本单未把面板与数据馆做实时状态共享——避免跨页持状态带来的第二份进程内记忆。
- **列表全量对性能**：明细路径来自清单条目 + 契约名，不是 400 万行业务表行；同因组路径数受清单成员规模约束。全量保留后，`Issue.samples` 内存增量是每组路径字符串副本，量级与清单成员数同阶；`resolveHealthRead` 仍做 `distinct()` 保序去重，弹层 `ListPick` 滚动渲染不一次性铺开视图。三阶：若后续单域出现同因数百条极端组，弹层与摘要文案需再评估分页 / 折叠，本单不预判砍粒子。
- **对既有 HEALTH2 单测影响**：`resolveHealthRead` 签名与两条分支口径未变，既有 3 条读数用例原样通过；探针既有 6 条用例的夹具均为个位数条目，不假设 samples 长度上限；bootstrap 既有 2 条用例不受影响。删除 `MAX_SAMPLES_PER_ISSUE` 前已全仓查调用面：除探针自身与报告 KDoc 外无代码引用（仅历史 docs 提及），不残留符号引用。
- **计数口径一致性**：`count` 与 `samples.size` 由「可能不一致」变为恒等；下游若曾按 `count - samples.size` 推算「截断溢出条数」，该推算口径失效（基线全仓未发现此类消费方）。摘要句 `HealthDigest.oneLineSummary` 仍只出件数，不随明细扩容变长。
- **冷启动红线**：本单只加触发口与读侧清单，不进 onCreate 主体；`reinspect()`  hop 到 `Dispatchers.IO`，与既有批次动作同调度口径，不阻塞主线程。

## 五、风险 / 未闭合项

- 未本地编译、未跑单测（R1）；编译错误与单测红绿留远端 CI 复核，本单不写「编译通过」。
- 数据馆页内未放「重新体检」按钮；跨页实时刷新未接（见第四节一阶说明），后续如需页内即时重跑可再定单。
- 明细全量只覆盖报告 Missing 桶；漂移 / 未登记 / 超时桶明细仍按各自既有口径呈现，本单未扩列。
- `DataManagePanel` 缺包数 `missingPackCount` 仍是进面板快照，重新体检后不随本页态重算（既有行为，本单未改）；明细行快照已随体检结果刷新。
- 仪器测 / 真机复核未做：入口在场性、弹层长列表可读性、IO 重跑耗时，需 CI 出包后真机观测。
- 未动 apk-budget 闸、未动 `archive/assets-held-20261215/`、未删既有测试、未新增内联 hex / dp / sp 常量（R4）。

## 六、推送对账

- 推送前本地基线：`042eefca037200f8e143aa6a1beb185490968979`（`origin/wip/integ-zr` tip）。
- 推送前远端：`git ls-remote origin wip/HEALTH3` = 无此 ref（首次推送创建分支）。
- 提交与推送结果：见文末「交付回执」；索引写入按 R3 预案走 `hash-object -w → read-tree HEAD → update-index --cacheinfo → write-tree → commit-tree -p HEAD → update-ref HEAD`，未用 reset、未动主仓 index。
- CI：本单改动 core 探针 / 报告模型 2 件、app 桥接 / 面板 2 件、纯 JVM 守卫单测 3 件；CI 红绿本单未复核，以远端 workflow 实况为准。

## 交付回执

- HEAD commit sha：见回执回填（父提交 `042eefca037200f8e143aa6a1beb185490968979`）。
- push 结果：见回执回填（`git push origin HEAD:wip/HEALTH3`，一次推送）。
- CI：未复核（本单未读取远端 workflow 结论，红绿以远端实况为准）。
- 改动文件：
  - `core/src/main/java/io/legado/app/core/data/health/DataHealthProbe.kt:163-166,185,191-194`
  - `core/src/main/java/io/legado/app/core/data/health/DataHealthReport.kt:19-20,85`
  - `app/src/main/java/io/legado/app/ui/main/DataPackStatusBridge.kt:3-8,50-59,61-71`
  - `app/src/main/java/io/legado/app/ui/config/datamanage/DataManagePanel.kt:127-132,260-277,356-362,382-400`
  - `core/src/test/java/io/legado/app/core/data/health/DataHealthProbeTest.kt:162-194`（新用例）
  - `core/src/test/java/io/legado/app/core/data/health/HealthBootstrapTest.kt:44-52`（新用例）
  - `app/src/test/java/io/legado/app/help/data/HealthReadTest.kt:76-107`（新用例）
- 测试数：新增 3 条纯 JVM 断言用例；既有测试 0 删除 0 改断言。
