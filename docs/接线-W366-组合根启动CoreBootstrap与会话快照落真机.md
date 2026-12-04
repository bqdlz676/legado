# W-366 接线·组合根启动 CoreBootstrap（注入 AndroidPersistencePort，会话快照落真机）

- 基线：`68d3ea4164b9eb0685c840a0ca46b3db5fd01431`（wip/a2-w347）
- 范围：只在 wt-w347 工作树；未碰主工作树 legado、legado-b、wt-w344/345/346、wt-d348。
- 验证口径：禁本地编译（未跑 gradlew/gradle/javac/kotlinc）；编译 + 单测留云端 CI，标 `state: 待验`。

## ① 文件清单（绝对路径 + 职责）

1. `/home/user/Doubao/chats/38454122521460994/wt-w347/app/src/main/java/io/legado/app/App.kt`
   改。组合根预热块内新增一次 `CoreBootstrap.boot(...)` 调用：构造 AssetManager 后端的 `MapAssetSource` 资产源与 `AndroidPersistencePort` 持久化口并注入；装配产物 `BootResult` 持有的可空字段随 App 进程存活；幂等闸 + `runCatching` 兜底，不阻启动、不崩。
2. 既有件未改：`AndroidPersistencePort.kt`、`CoreBootstrap.kt`、`CoreServices.kt`、`CoreWiringTable.kt`、`SessionSnapshotStore.kt`、契约单测断言，本单零改动。

## ② boot 参数逐个实参对照

`boot` 签名（core 原件逐字）：

```
fun boot(
    assets: AssetSource,
    degradationLog: DegradationLog = DegradationLog(),
    disk: PackDiskPort? = null,
    persistence: PersistencePort? = null,
    budget: DeviceBudget? = null,
    elapsedMs: Map<String, Long> = emptyMap(),
): BootResult
```

逐个对照：

1. `assets: AssetSource` — 已注入。`MapAssetSource { path -> runCatching { appContext.assets.open(path)?.use { it.readBytes() } }.getOrNull() }`；缺件 / 读失败返 null，不抛穿透。`MapAssetSource` 是 core 端口文件内自带的 Android 注入实现（KDoc：生产装配把 AssetManager 读出的字节包成 lambda 注入）。
2. `degradationLog: DegradationLog` — 未传，走默认值 `DegradationLog()`（进程内环形缓冲，默认容量 256）。
3. `disk: PackDiskPort?` — 传 `null`。app 层尚无 `PackDiskPort` 生产实现（grep 零命中），包层按内置源回落；未为调通编一个假实现。
4. `persistence: PersistencePort?` — 已注入 `AndroidPersistencePort(this@App.applicationContext)`。
5. `budget: DeviceBudget?` — 传 `null`。app 层尚无设备内存预算快照生产者（系统内存读数 / 堆上限归一），走默认口径；未编造数字凑一个 `DeviceBudget`。
6. `elapsedMs: Map<String, Long>` — 未传，走默认 `emptyMap()`（各域实测耗时按 0，不判超预算跳过）。

## ③ 缺失端口 / 生产者清单与处理

- `PackDiskPort`（数据包磁盘口）：无 app 实现 → 传 null；`PackWiring.build` 内部对 null 磁盘口走内置源，缺域留痕不崩。
- `DeviceBudget` 生产者（设备内存预算快照）：无 app 实现 → 传 null；core 侧不读系统内存 API，预算裁决口径待后续接平台读数后再注入。
- `TtsPort` / `AudioFocusPort`：不在 `boot` 入参（core 装配表尚未挂这两个域的槽位），本单不涉及；后续挂槽时再补 app 适配器。
- 除 `assets` 外，`boot` 其余入参均为可空可选；本次只硬接 `persistence`，其余按 null / 默认值交付。

## ④ grep 原文（提交前自查）

`CoreBootstrap.boot(` 在 app 层命中（1 处生产调用）：

```
app/src/main/java/io/legado/app/App.kt:153:                    coreBootResult = CoreBootstrap.boot(
```

全仓（含 core / app 生产与测试）`CoreBootstrap.boot` 调用点仅此一处：

```
app/src/main/java/io/legado/app/App.kt:153:                    coreBootResult = CoreBootstrap.boot(
```

`AndroidPersistencePort(` 命中（1 处构造点 + 1 处类声明）：

```
app/src/main/java/io/legado/app/App.kt:152:                    val persistence = AndroidPersistencePort(appContext)
app/src/main/java/io/legado/app/help/AndroidPersistencePort.kt:29:class AndroidPersistencePort(context: Context) : PersistencePort {
```

接线前复核：app 层 `CoreBootstrap` / `BootResult` / `MapAssetSource` 既有引用为零（无重复 boot 风险点）；`PackDiskPort` app 层实现为零。

纯度闸：`data_scripts/check-core-purity.py` rc=0，2606 个 core .kt 无平台 / androidx 与 ui 反向依赖；`App.kt` 括号配平（braces/parens/brackets 差值均为 0）。

## ⑤ 接线三跳 `文件::符号`

1. 构造端口：`app/src/main/java/io/legado/app/App.kt::AndroidPersistencePort(appContext)`（applicationContext 构造，随 App 存活）。
2. 注入：`app/src/main/java/io/legado/app/App.kt::CoreBootstrap.boot(assets = assets, persistence = persistence)`。
3. 挂槽：`core/src/main/java/io/legado/app/core/bootstrap/CoreBootstrap.kt::wire(SESSION_SNAPSHOT) { SessionSnapshotStore(persistence) }`；门面取件口 `coreBootResult.services.sessionSnapshot`（可空，缺域为 null）。

## ⑥ 时序 / 生命周期口径

- 位置：`Coroutine.async { ... }` 预热块内独立 `launch`，与 chronology / bubble / person 三条预热同型；不在 `onCreate` 同步热路径上阻塞首屏。
- 幂等：块内 `if (coreBootResult != null) return@runCatching` 幂等闸，boot 每进程只调一次；接线前已全仓复核无既有调用点。
- Context：用 `this@App.applicationContext`，不持 Activity 引用；端口对象在预热块构造一次，不在帧 / 回调里重复 new。
- 兜底：`boot` 内部逐域 try/catch（单域失败只落 `Failed` 不穿透兄弟域）；整轮异常由外层 `runCatching` 兜住，`AppLog.put("CoreBootstrap 装配失败", it)` 留痕，不阻启动、不崩。

## 「现在 App 启动后会话快照真的会落盘吗」一句结论

会：进程启动后 core 门面随预热块装配，`services.sessionSnapshot` 持有经 `AndroidPersistencePort` 落命名 prefs 文件 `luowen_persistence` 的快照消费者；阅读层从该门面取件调 `save` / `restore` 后，快照能在真机存住、进程重启按同键读回；阅读层取件接入不在本单范围。

## 二阶三阶影响

- 二阶：装配产物挂在 App 字段上，端口与门面不被 GC；后续接 `PackDiskPort` / `DeviceBudget` 时只改 `boot(...)` 实参，预热块结构不动。会话快照经命名 prefs 落盘后，`session/` 前缀与未来复习计划等域分槽，`listPrefix` 互不串域。
- 三阶：门面 `CoreServices.fieldOf(SESSION_SNAPSHOT)` 可被体检页 / 后续阅读链统一遍历取件；`boot` 的逐域降级留痕可直接进未来启动体检页展示。
- 反向推演：未在 app 层造第二份持久化 / 资产抽象；`MapAssetSource` 复用 core 自带注入实现，`AndroidPersistencePort` 复用 W-356 生产适配器；core 仍零平台依赖，平台句柄只封在 app 组合根与适配器内。

## 反例 / 边界

- 启动失败：整轮 boot 抛异常被 `runCatching` 兜住，`coreBootResult` 留 null，不崩、不放假壳；消费方见 null 走自己的降级出口。
- 缺件资产：资产源 open / 读失败返 null，对应域落 Failed / Skipped 留痕，不穿透到兄弟域。
- 缺端口：`disk` / `budget` 为 null 时包层走内置源、预算按未注入口径；不臆造平台读数。
- 坏快照：适配器半在场条目跳过；快照串损坏由 `ReadingSessionSnapshot.decode` 收口为非法态，不当有效快照。
- 时序边界：预热块跑在协程调度上，首屏前不一定完成；若阅读页在门面未就位时打开，见 `sessionSnapshot == null`，不阻塞阅读主链。
- 待 B 段：阅读层从 `coreBootResult.services.sessionSnapshot` 取件存读的接入；`PackDiskPort`、`DeviceBudget` 平台实现；`TtsPort` / `AudioFocusPort` 装配槽位与适配器。

## 认知成本

- 新读者入口：先读 `core/bootstrap/CoreBootstrap.kt` 的 `boot` 签名与逐域 wire 逻辑，再读 `App.kt` 预热块看实参怎么注入；`W-356` 报告看适配器落盘口径，`W-347` 报告看消费者委托链。
- 命名：`coreBootResult` 表「装配产物句柄」，与既有 `appDb` / `appCtx` 体例一致；实参名 `persistence` / `assets` 与 `boot` 形参逐字对齐，无同义改名。
- 边界记录：本单只打通组合根到门面这一跳；阅读链取件、端口平台读数属后续切片，不在本件补全，避免在启动块里堆阅读层职责。
