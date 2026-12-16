# wip-HEALTH 交付报告：数据体检层接到 App 启动链

- 工作树：`scratch/wt-health`，分支 `wip/HEALTH`，基线 HEAD `5f0968d7c87c6f145101cf797046223614daef29`（即 `wip/SLIMGATE2` 头部）。
- 范围：把 core 已入库但 app 层从未构造的体检器官（`AssetResolver` / `DataHealthProbe` / `HealthBootstrap` / `HealthEntry`）接到启动链；体检只读，不改既有包优先 / 内置回落解析链。
- 自检口径：本单未跑任何本地编译（gradlew / gradle / javac / kotlinc 全禁，R1）；单测未在本单内执行，红绿以远端 CI 实况为准。
- 远端推送：`git push origin HEAD:wip/HEALTH`（唯一一次 push，HEAD sha 与对账见文末第八节）。

## 一、权威现状段引用（逐字摘自 `scratch/wt-slimgate2/wip-SLIMGATE2-交付.md` §8.4）

> core 层器官已入库：`core/src/main/java/io/legado/app/core/data/source/AssetResolver.kt`（构造 `source: AssetSource, catalog: ManifestCatalog, degradationLog: DegradationLog`，四级分级 Healthy / Unlisted / Drifted / Missing）、`core/data/health/DataHealthProbe.kt`（构造 `AssetResolver + AssetSource`，单域 2 秒预算护栏）、`HealthBootstrap.boot(probe)` / `HealthEntry`；对应单测齐备（`AssetResolverTest`、`DataHealthProbeTest` 等）。

> app 接线层未装配：`app/src/main/java/io/legado/app/help/data/DataAssets.kt` 只装了 `PackWired`（`PackAssetResolver` / `PackAssetSource` / `DegradationLog` / `PackManifest`），没有构造 core 的 `AssetResolver`，也没有新建 `DataHealthProbe`。全 `app/` grep 不到 `HealthBootstrap`、`DataHealthProbe`、`core.data.source.AssetResolver` 的任何引用；`App.kt` onCreate 引导序列（`AudioBootstrap.init()` / `GateRuleBootstrap.install()` / `BundledBooksBootstrap` 旁）未调体检 bootstrap。

> 并存两套解析：既有 `PackAssetResolver`（包优先 / 内置回落）与新 core `AssetResolver`（清单对账分级）需明确委托关系，降级日志只写一套，避免双记 issue。

> 分级口径回算：已移出 held 的件不在 `data_manifest.json` 登记，不会被探针摊平成假 Missing；`_` 前缀索引 / 未解表不在登记口径内，会落 Unlisted 桶，属预期而非缺陷。

本单核对结论：§8.4 所述「app 层零引用」在基线 HEAD 复核成立（`git grep HealthBootstrap|DataHealthProbe|core.data.source.AssetResolver HEAD -- app/src/main` 无命中）；core 器官构造签名与 §8.4 描述一致。

## 二、规格锚点（`docs/落文-规格切片` 逐字引用）

- 「体检」「数据健康」「健康度」：**切片未直接写**。全目录 grep 命中的 `Missing` 均为气泡兜底语境（`切片-02-气泡协议.md:21`、`切片-27-国学宇宙观层.md:742/768/998`），不是数据体检 / 清单对账口径；数据馆分级结论的规格依据以 §8.4 现状段为准。
- 启动时序相关锚点（体检首轮挂后台协程、不进 onCreate 主体的直接依据）：
  - `切片-08-性能红线.md:50`：「| Application.onCreate | 串行加载所有字典 | 字典加载→协程并行 + 只加载索引（正文延迟读） | 冷启 ≤ 1.2s |」
  - `切片-04-组件系统.md:24`：「| 启动 → 看到书架 | ≤ 1.8s | `performance.now()` 首帧 |」

## 三、改动清单（file:line，改后行号）

### 3.1 `core/src/main/java/io/legado/app/core/pack/wire/PackWiring.kt`

- 类 KDoc（14–20 行）：补两套解析的委托关系与「日志只写一套」口径说明。
- `data class PackWired` 新增两个累加字段（不改动既有 `resolver / index / hooks` 三字段顺序与类型）：
  - 27 行 `val coreResolver: AssetResolver`：被外层委托的底层清单对账解析器。
  - 29 行 `val catalog: ManifestCatalog`：`data_manifest.json` 载入的清单目录。
- `buildWired`（68–69 行）：把装配段已有的局部 `resolver` / `catalog` 透传进 `PackWired`；不新起源、不新起日志——`safeLog` 仍同时喂 `PackPresenceIndex` 与 `AssetResolver`（62–63 行既有逻辑未动）。

### 3.2 `app/src/main/java/io/legado/app/help/data/DataAssets.kt`

- import（3–7 行）：`DataHealthProbe`、`AssetResolver`、`ManifestCatalog`。
- `wired` 装配段注释（67 行）：补「包解析器 + 底层 core 解析器 + 清单目录 + 索引 + 钩子，同源同日志」。
- 对外暴露（78–97 行）：
  - 88 行 `val healthResolver: AssetResolver get() = wired.coreResolver`：体检底层解析器。
  - 91 行 `val healthCatalog: ManifestCatalog get() = wired.catalog`：体检清单目录。
  - 97 行 `fun newHealthProbe(): DataHealthProbe = DataHealthProbe(healthResolver, source)`：探针工厂；源复用既有私有 `source`（`PackAssetSource(disk, wired.index, builtin)`），不另起一套源。
- 既有 `resolver: PackAssetResolver`、`missSnapshot() / hasMiss()`、`open / exists / bytes / readBytes / readText / list` 全部未改签名、未改口径。

### 3.3 `app/src/main/java/io/legado/app/App.kt`

- import：26 行 `io.legado.app.core.data.health.HealthBootstrap`；51 行 `io.legado.app.help.data.DataAssets`。
- onCreate 引导序列（147–154 行）：在既有 `Coroutine.async`（默认 `Dispatchers.IO`）后台块内，人物预载 launch 之后、音效接线 launch 之前，新增：

```kotlin
launch {
    runCatching { HealthBootstrap.boot(DataAssets.newHealthProbe()) }
        .onFailure { AppLog.put("数据体检首轮装配失败：${it.message ?: it.javaClass.simpleName}", it) }
}
```

- 注入点说明：`DataAssets` 全惰性装配，首次在后台协程触达才构造源 / 索引 / 解析器，不依赖 onCreate 前完成初始化；`HealthBootstrap.boot(probe)` 内部未内置 try/catch（已读源码核实），异常收口在本处 `runCatching`，不向启动链穿透。
- 未改动 `AudioBootstrap.init()` / `GateRuleBootstrap.install()` / `BundledBooksBootstrap` 等既有引导次序。

## 四、两套解析委托关系结论

- **主（对外读取链）**：`PackAssetResolver`（`DataAssets.resolver`）。包优先 → 内置回落；Missing 结论额外带 `needsPack` 与 `packTier` 归属标注。判定次序（在场 / 清单 / 漂移）全部委托底层件，外层只补归属标注，不重复记降级日志（其类注释既有口径：「不重复记降级日志（底层 Missing / Drifted 已各记一条）」）。
- **辅（底层对账件）**：core `AssetResolver`（`DataAssets.healthResolver` = `wired.coreResolver`）。按 `data_manifest.json` 做四级分级 Healthy / Unlisted / Drifted / Missing；体检层全域探测直接取它，不经外层包归属标注。
- **同源、同目录、同日志**：探针与读取链共用同一个 `PackAssetSource`（disk / index / builtin 两段式供数）、同一个 `ManifestCatalog`、同一个 `DegradationLog`（环形 256 条，装配段一只实例）。降级 issue 只由底层 `AssetResolver` 在 Missing / Drifted 分支写一次；`PackAssetResolver` 与 `DataHealthProbe` 均不另起日志实例。
- **体检只读**：探针只调 `resolve` 取在场判定与字节数（流式口径，不展开正文），不改数据包、不改清单、不写磁盘；既有 `missSnapshot / hasMiss` 兜底链原样保留，未被改坏。

## 五、测试

### 5.1 纯 JVM 新增断言（core 测试树，不引 Android / ui 类型）

- `core/src/test/java/io/legado/app/core/pack/wire/PackWireTest.kt` 新增用例：
  - `体检层委托 外层与底层共用目录源日志 Missing 只记一条`：断言 `wired.coreResolver` / `wired.catalog` 非空；外层与底层 `degradationSnapshot()` 内容一致（同一套共享日志）；一次 Missing 只记一条 issue，不双记。
- `core/src/test/java/io/legado/app/core/data/health/HealthBootstrapTest.kt`（新文件）：
  - `boot 返入口并落首轮报告 摘要可读`：`HealthBootstrap.boot(probe)` 返非空入口，`lastReport()` 落存最近报告，`oneLineSummary()` 可读。
  - `重复 boot 沿用既有实例 不覆盖后装入口`：二次 `boot` 返回同一实例；`entry()` 与已登记入口同一引用。
  - 说明：`entry` 是进程内全局态，用例不假定「未启动为 null」（同进程其他用例可能已 boot）。

### 5.2 需仪器测 / 静态核验项（未执行，不编造）

- `DataAssets.newHealthProbe()` 在真实 `appCtx` / `AssetManager` 下的装配结果：`DataAssets` 惰性件依赖 Android Context，纯 JVM 无法构造，本单只做了 import 路径、构造签名与 core 器官逐字对齐的静态核验。
- `App.onCreate` 后台 launch 实际触发首轮体检、`HealthEntry.lastReport() / oneLineSummary()` 在数据馆页被消费：需仪器测试 / 真机复核。
- 既有 core 测试（`AssetResolverTest`、`DataHealthProbeTest`、`ManifestCatalogTest`、`PackWireTest` 旧用例）未删、未改断言。

## 六、二阶 / 三阶影响

- **冷启动耗时**：首轮体检挂在 `Coroutine.async`（IO 调度）的独立 `launch` 里，不进 onCreate 主体，不占 1.2s / 1.8s 冷启红线；探针逐域 2 秒预算护栏，到点收口标 timeout 继续下一域。二阶：首启后台多一轮全清单对账，IO 争抢与人物 / 气泡 / 音效等既有后台预载叠加；三阶：低端机后台 IO 峰值与电量影响需真机观测，本单无量产数据。
- **降级日志量**：仅 Missing / Drifted 写环形缓冲（容量 256），与读取链共用一份，不双记。二阶：首轮全量核对会把「契约登记但缺包」的件一次性刷入缓冲，读数比按需触发的 `missSnapshot` 多；三阶：数据馆若改读该快照，缺包提示量上升，属分级口径预期，不是故障放大。
- **held 件会不会被报成 Missing**：已核对 `data_manifest.json` 未登记 `dict/en_dict.tsv` 与三件 `_todo_*.tsv`（清单内仅 `dict/en_dict.bin`，属另一资产）；held 件不在登记口径，探针不会摊平成假 Missing。`_` 前缀索引 / 未解表落 Unlisted 桶，按 §8.4 风险段属预期。
- **数据馆 UI**：本单只接装配与启动触发，未接消费方；`HealthBootstrap.entry()` 为 null 时，页面仍应回落既有 `missSnapshot` 空态，不得假定入口在场。§8.4 第 3 步（存储 / 数据馆页改读 `entry()` 报告）留后续单。
- **核心装配链**：`CoreRuntime.boot()` 当前仍未被 `App.kt` 调用（既有现状，本单不改）；本单新增的体检入口与 `CoreRuntime.services` 是两条独立装配线，互不阻塞。

## 七、风险 / 未闭合项

- 未本地编译、未跑单测（R1）；编译错误与单测红绿留远端 CI 复核。
- APK 内被压缩的资产经 `AssetManager.openFd` 可能取不到长度（返 -1），底层 resolver 会落 Drifted 桶并记一条 issue——这是 core 既有口径，本单未改；首轮体检是否大面积 Drifted，需全量树 / CI / 真机复核。
- 数据馆页 / 存储消费方尚未改读 `HealthEntry` 报告（§8.4 第 3 步）；当前 UI 仍只见 `missSnapshot`。
- 清单字段适配（§8.4 第 4 步）：`ManifestCatalog.load` 解析 `path / domain / rows / bytes / sha256 / generator / snapshot`，与现清单条目字段对齐，未发现字段缺口；契约未登记不阻断读取。
- `HealthBootstrap.boot` 自身不捕获异常；当前唯一调用点在 App.kt 已 `runCatching` 收口。后续若新增调用方，需各自收口，或回 bootstrap 内补统一捕获。
- 未动 apk-budget 闸、未动 `archive/assets-held-20261215/` 任何文件、未删既有测试、未新增内联 hex / dp / sp 常量（R4）。

## 八、推送对账

- 推送前本地：`git rev-parse HEAD` = `5f0968d7c87c6f145101cf797046223614daef29`（基线）。
- 推送前远端：`git ls-remote origin wip/HEALTH` = 无此 ref（首次推送创建分支）。
- 提交：`1708f351554f55a554cde5cb9f3da29dfc5f49dc`（父提交 `5f0968d7c87c6f145101cf797046223614daef29`，树 `129b1ed94ecf551bd85aa8382e2ffab5d5c21404`）；`diff-tree -r` 核对仅六件改动：`App.kt`、`DataAssets.kt`、`PackWiring.kt`、`PackWireTest.kt`、新增 `HealthBootstrapTest.kt`、本报告。
- 提交过程：`git commit` 挂起超时（exit 124），按 R7 预案改走 `write-tree → commit-tree -p HEAD → update-ref HEAD`，未用 reset、未动主仓 index。
- 推送：`git push origin HEAD:wip/HEALTH`，结果 `* [new branch] HEAD -> wip/HEALTH`，一次推送成功。
- 推送后对账：`git ls-remote origin wip/HEALTH` = `1708f351554f55a554cde5cb9f3da29dfc5f49dc`，与本地 `git rev-parse HEAD` 一致。
- CI：本单改动 core 装配件 + app 接线 + 两条 core 测试；CI 红绿未在本单内复核，以远端 workflow 实况为准。
