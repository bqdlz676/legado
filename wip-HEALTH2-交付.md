# wip-HEALTH2 交付报告：数据馆页改读 HealthEntry 报告，null 回落 missSnapshot

- 工作树：`scratch/wt-health2`，分支 `wip/HEALTH2`，基线 HEAD `fa15a91f781ba9ebc1179ca03f77219f899835b8`（即 `wip/HEALTH` 头部，编译绿、Verify 在排）。
- 范围：收口 HEALTH 单未闭合项第 1 条——数据馆页 / 存储消费方改读 `HealthEntry` 最近一轮体检报告；入口缺席或尚未体检时回落既有 `missSnapshot` 链，不返空页、不崩。
- 自检口径：本单未跑任何本地编译（gradlew / gradle / javac / kotlinc 全禁，R1）；单测未在本单内执行，红绿以远端 CI 实况为准。
- 远端推送：`git push origin HEAD:wip/HEALTH2`（唯一一次 push，HEAD sha 与对账见文末第六节）。

## 一、基线现状（逐字回源 fa15a91f7）

- 体检器官已在 HEALTH 单接进启动链：`App.kt` 后台 launch 内 `HealthBootstrap.boot(DataAssets.newHealthProbe())`；`HealthEntry` 持有最近一轮 `DataHealthReport`（`lastReport()`）与一句话摘要（`oneLineSummary()`）；入口缺席时 `entry()` 返 null。
- 数据馆消费方现状：
  - `PackRuntime.rows()`（`help/data/PackRuntime.kt:150`）逐片算 `missing = DataAssets.missSnapshot().any { it in spec.memberPaths }`——缺片标记只认运行期「用到哪缺到哪」记下的快照。
  - `PackManagerController.snapshot()` 把 `PackRow` 映射成 `PackView`；`DataStoreScreen` 汇总条 / 卡片渲染本件快照。
  - `DataPackStatusBridge`（设置 / 管理页数据状态区）经 `PackRuntime.rows()` 现算缺包数，同一条 missSnapshot 口径。
- 基线全 `app/` 除启动接线外，没有任何页面读 `HealthBootstrap.entry()` / `lastReport()` / `oneLineSummary()`。

## 二、改动清单（file:line，改后行号）

### 2.1 `app/src/main/java/io/legado/app/help/data/HealthRead.kt`（新文件）

- 纯函数读数收口 `resolveHealthRead(report: DataHealthReport?, missSnapshot: List<String>): HealthRead`，不触达 `HealthBootstrap` 全局态、不读盘不联网，报告与快照都由调用方注入，便于纯 JVM 单测逐例核对两条分支。
- `HealthRead(summaryLine: String?, missingPaths: List<String>, fromReport: Boolean)`：
  - 报告非 null：`summaryLine = HealthDigest.oneLineSummary(report)`；`missingPaths` 取报告 `Issue.LEVEL_MISSING` 桶的代表路径 + 保留明细，去重保序；`fromReport = true`。漂移 / 未登记 / 超时桶不进缺失集。
  - 报告为 null：`summaryLine = null`（回落分支不造体检文案）；`missingPaths = missSnapshot.distinct()`；`fromReport = false`。

### 2.2 `app/src/main/java/io/legado/app/help/data/PackRuntime.kt`

- 11 行：import `io.legado.app.core.data.health.HealthBootstrap`。
- 154–157 行：新增私有 `healthMissingPaths()`——`runCatching { HealthBootstrap.entry()?.lastReport() }` 取最近一轮报告快照（不触发新探测），交 `resolveHealthRead` 出缺失路径集；任一段异常兜底到 `DataAssets.missSnapshot()`，不出空集假装完好。
- 169 行：`missing = healthMissingPaths().any { it in spec.memberPaths }`，替换原直读 `DataAssets.missSnapshot()`。
- `PackRow.missing` KDoc（39 行）口径同步：报告 Missing 桶优先，入口缺席回落快照。

### 2.3 `app/src/main/java/io/legado/app/ui2/datapage/PackManagerController.kt`

- 5 行：import `HealthBootstrap`；21 行：import `resolveHealthRead`。
- 215–224 行：新增 `fun healthSummaryLine(): String?`——报告在场回读 `HealthEntry` 一句话摘要；入口缺席 / 未体检返 null；只读最近一轮报告快照，不新建探针、不触发探测；`runCatching` 收口，异常兜底 null 不抛穿透到页面。
- 类 KDoc 数据口径（44 行）与 `PackView.missing` KDoc（119 行）同步为「报告优先、快照兜底」。
- 既有 `resolver / missSnapshot() / hasMiss() / open / exists / bytes / readBytes / readText / list` 签名与口径未改；`snapshot() / verify / downloadPack / repairPack / fillAll / reverifyAll` 动作链未动。

### 2.4 `app/src/main/java/io/legado/app/ui2/datapage/DataStoreScreen.kt`

- 79 行：`remember { PackManagerController.healthSummaryLine() }` 取体检摘要，页面组合期只读一次。
- 144 行：`DataStoreMetaBar` 传入 `healthLine`。
- 331–353 行：`DataStoreMetaBar` 增可选参 `healthLine: String? = null`；原单行版本条改为上下两行的 `Column`，体检摘要行只在 `!healthLine.isNullOrBlank()` 时渲染——null / 空串自隐藏，不吞列表槽位；颜色 / 字号沿用既有 `textTertiary` + `11.sp`，未新造文案与样式组件，未动外观 token。

### 2.5 `app/src/test/java/io/legado/app/help/data/HealthReadTest.kt`（新文件，纯 JVM）

- 3 个用例（方法名不含 `. : ; / [ ] \ < >`）：
  1. `报告在场时消费摘要与缺失路径 不混入快照兜底`：断言 `fromReport`、摘要含「件正常」、Missing 桶代表路径与明细入选、漂移桶路径不入选、快照兜底路径不混入。
  2. `报告缺席时回落 missSnapshot 不造体检摘要`：断言 `fromReport=false`、`summaryLine=null`、缺失路径原样回落快照。
  3. `报告缺失路径同因重复去重保序`：代表路径与明细重复只留一条，次序保留。
- 既有 core / app 测试未删、未改断言。

## 三、口径与接线结论

- **报告优先、快照兜底**：页面缺片标记与体检摘要都先读 `HealthBootstrap.entry()?.lastReport()`；entry 为 null（未启动 / 装配失败 / 进程内未 boot）或报告为 null（尚未体检）时，整条回落 `DataAssets.missSnapshot()` 既有路径，页面四态（Loading / Ready / Empty / Error）与重试触点不变。
- **不重复探测**：页面只读入口持有的最近一轮报告快照，不在数据馆打开时新建 `DataHealthProbe`、不跑全域对账；探针仍由 `App.kt` 后台首轮 `HealthBootstrap.boot(...)` 装配（HEALTH 单既有接线，本单未改 `CoreRuntime.boot`、未碰 `App.kt` 既有 async 逻辑）。
- **存储消费方联动**：`DataPackStatusBridge.missingItems() / missingCount()` 经 `PackRuntime.rows()` 取数，缺片口径自动随本单切换为报告优先；设置页缺包数展示同一来源，无双口径。
- **未引入新依赖**；未新增内联 hex / dp / sp 色值；空态三变体（FirstRun / SearchNoResult / Unavailable）未新造。

## 四、二阶 / 三阶影响

- **数据馆首屏耗时**：页面新增的两次读数都是内存动作——`entry()` 是 `@Volatile` 引用读，`lastReport()` 返既有快照，`missSnapshot()` 是加锁遍历内存链表去重副本；不新建探针、不读盘、不联网。摘要文案由 `HealthDigest` 在报告既有结构上逐域求和，问题数受探针上限约束（每 issue 明细 20 条）。二阶：组合期 `remember` 只取一次，滚动 / 刷新不重复算；三阶：报告是首轮体检的封闭快照，页面停留期间新缺件不会即时反映到摘要，需下一轮 `refresh()` 后更新（本单未接页面内重新体检入口，见未闭合项）。
- **既有 missSnapshot 语义**：报告在场时，缺片标记从「运行期触发过的缺失」换成「全库对账 Missing 桶结论」；漂移 / 未登记件不再被标成缺片，仍由既有校验结论（Broken / Unverified）与摘要句呈现。entry 缺席时旧语义原样保留，不退化。风险边界：报告 Missing 桶同因合并后明细截断到 20 条 / issue，超出样本的成员在逐片标记上可能漏标；这是探针既有截断口径，本单未放大也未绕过。
- **存储占用展示口径一致性**：汇总条「体积」仍取清单 `spec.bytes`（包级声明字节），本单未改；报告 `summary` 是件数口径（healthy / degraded / missing / total），不折算字节，两套口径未混用。`missingFiles`（资产级件数）与汇总条「缺片」（包级片数）单位不同，本单未把二者塞进同一卡片，避免数字对不上。
- **冷启动链**：本单只改读侧，启动序列、后台 launch 次序、`HealthBootstrap.boot` 异常收口（App.kt `runCatching`）均未动；体检首轮仍是后台 IO，不进 onCreate 主体、不碰冷启红线。

## 五、风险 / 未闭合项

- 未本地编译、未跑单测（R1）；编译错误与单测红绿留远端 CI 复核，本单不写「编译通过」。
- 页面「重新载入 / 重校验全部」走既有 `PackManagerController` 动作链，不触发 `HealthEntry.refresh()`；页面内尚无「重新体检」入口，报告停留在首轮结果。留后续单接。
- 报告 Missing 明细 20 条 / issue 截断，超界成员逐片标记可能不全；需要全量缺失清单时应回源 `DegradationLog` / 探针全量结果。
- `DataManagePanel` 缺包数仍是包级（rows 聚合），未直接读 `report.summary.missingFiles` 资产级件数；两套计数口径并存，后续若要统一需另定单。
- 仪器测 / 真机复核未做：真实 `appCtx` 下入口是否在场、摘要行在各皮肤色板下可读性、首屏读数耗时，需 CI 出包后真机观测。
- 未动 apk-budget 闸、未动 `archive/assets-held-20261215/`、未删既有测试、未新增内联 hex / dp / sp 常量（R4）。

## 六、推送对账

- 推送前本地基线：`fa15a91f781ba9ebc1179ca03f77219f899835b8`（`wip/HEALTH` 头部）。
- 推送前远端：`git ls-remote origin wip/HEALTH2` = （待对账，首次推送创建分支）。
- 提交与推送结果：见文末「交付回执」（commit 走 `write-tree → commit-tree -p HEAD → update-ref` 预案，若 `git commit` 挂起超时；未用 reset、未动主仓 index）。
- CI：本单改动 app 读侧三件 + 两个新文件（读数收口 / 单测）；CI 红绿本单未复核，以远端 workflow 实况为准。

## 交付回执

- HEAD commit sha：（提交后回填）
- push 结果：（推送后回填）
- 改动文件：
  - `app/src/main/java/io/legado/app/help/data/HealthRead.kt:1-64`（新）
  - `app/src/main/java/io/legado/app/help/data/PackRuntime.kt:11,39,149-159,169`
  - `app/src/main/java/io/legado/app/ui2/datapage/PackManagerController.kt:5,21,44,119,215-224`
  - `app/src/main/java/io/legado/app/ui2/datapage/DataStoreScreen.kt:79,144,331-353`
  - `app/src/test/java/io/legado/app/help/data/HealthReadTest.kt:1-75`（新）
- 测试数：新增 3 条纯 JVM 断言用例；既有测试 0 删除 0 改断言。
