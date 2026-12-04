# W-373 接线·设备预算快照落真机（AndroidDeviceBudget + boot 注入替换 null）

- 基线：`3d7747f8df887778454ded739e0aa7d3f46e0fb0`（wip/a2-w347）
- 范围：只在 wt-w347 工作树；未碰主工作树 legado、legado-b、wt-w344/345/346、wt-d348。
- 验证口径：禁本地编译（未跑 gradlew/gradle/javac/kotlinc）；编译 + 单测留云端 CI，标 `state: 待验`。

## ① 文件清单（绝对路径 + 职责）

1. `/home/user/Doubao/chats/38454122521460994/wt-w347/app/src/main/java/io/legado/app/help/AndroidDeviceBudget.kt`
   新建。`DeviceBudget` 真机生产者：启动时刻从系统内存 API 取一次快照；读数失败按定义非法哨兵交付并 `AppLog` 留痕；不编造常量、不抛穿透。
2. `/home/user/Doubao/chats/38454122521460994/wt-w347/app/src/main/java/io/legado/app/App.kt`
   改（最小追加一处）：预热块 boot 调用构造 `AndroidDeviceBudget(appContext).snapshot()`，`boot(..., budget = budget)` 替换原 null；补一条 import；注释口径同步。未重构预热块、未动其它槽位。

未改：`DeviceBudget` 数据类定义、`BudgetPlanner` / `HealthScanPlan` 等 core 消费逻辑、契约单测断言。

## ② 字段逐个对照（字段 / 语义单位 / 取值 API / 未知时取值）

`DeviceBudget` 定义（`core/src/main/java/io/legado/app/core/data/budget/DeviceBudget.kt`）共三个入参字段，无电量、无屏幕档位字段：

1. `totalMemBytes: Long`
   - 语义 / 单位：设备总内存字节；定义约定 ≤0 视为非法。
   - 取值 API：`ActivityManager.getMemoryInfo(MemoryInfo)` → `MemoryInfo.totalMem`（`AndroidDeviceBudget.kt:36-41`）。
   - 未知时取值：取不到 / `totalMem ≤ 0` → 0L（定义非法哨兵，`sane=false`），并 `AppLog.put` 留痕。
2. `heapLimitBytes: Long`
   - 语义 / 单位：本进程堆上限字节；定义约定 ≤0 或超过总内存视为非法。
   - 取值 API：优先 `Runtime.getRuntime().maxMemory()`（JVM 运行时堆上限，仓内既有先例 `CrashHandler.kt:119`、`InkSpec.kt:101`、`LogUtils.kt:127`）；取不到回落 `ActivityManager.memoryClass`（MB）× 1024×1024 换算（`AndroidDeviceBudget.kt:57-60`）。
   - 未知时取值：两路都取不到 → 0L（非法哨兵，`sane=false`），留痕。
3. `reservedBytes: Long`
   - 语义 / 单位：数据面之外必须保留的字节（其它进程内模块、图片解码余量等）；定义约定为负或超过堆上限视为非法。
   - 取值 API：无真机 API 可测——这是政策余量而非设备读数；本件不编一个固定余量常量冒充实测值。
   - 未知时取值：定义非法哨兵 `-1L`（`RESERVED_UNKNOWN`，`:65`）；core 内建钳制到 0 并标 `sane=false`，预算裁决走保守降级。

派生字段（非入参，core 内建计算，不在本件取值）：

- `availableBytes`：堆上限 − 保留，钳在 `[0, 总内存]`，永不为负。
- `sane`：原始入参是否全部合法；false 时健康扫描主动收窄覆盖面（`HealthScanPlan.kt:107`）。

未取的系统读数：`MemoryInfo.availMem` / `lowMemory` / `threshold` 与 `BatteryManager`、`Configuration`——定义内无对应字段，本件不接；若 core 后续要低电档位 / 低内存阈值裁决，需先扩契约字段，本单不改签名。

## ③ 刷新语义

- 本件只在启动预热块取一次快照，对象随 App 存活；不监听运行期内存压力、不随状态变化重新读数。
- 若 core 后续要求实时预算（如后台切前台、内存压力反弹后重裁档位），需接 `ComponentCallbacks2.onTrimMemory` / 内存压力回调重新产出快照；本单不做该订阅。

## ④ grep 原文（提交前自查）

`DeviceBudget(` 生产构造点（适配器内 1 处；测试夹具另在 core test，不在 app 层）：

```
app/src/main/java/io/legado/app/App.kt:156:                    val budget = AndroidDeviceBudget(appContext).snapshot()
app/src/main/java/io/legado/app/help/AndroidDeviceBudget.kt:48:        return DeviceBudget(
```

`budget =` 实参行：

```
app/src/main/java/io/legado/app/App.kt:156:                    val budget = AndroidDeviceBudget(appContext).snapshot()
app/src/main/java/io/legado/app/App.kt:161:                        budget = budget,
```

逐字段取值 API 行号：

```
app/src/main/java/io/legado/app/help/AndroidDeviceBudget.kt:36: ActivityManager.MemoryInfo().also { info ->
app/src/main/java/io/legado/app/help/AndroidDeviceBudget.kt:37: runCatching { am.getMemoryInfo(info) }.getOrNull()
app/src/main/java/io/legado/app/help/AndroidDeviceBudget.kt:41: memInfo?.takeIf { it.totalMem > 0L }?.totalMem ?: 0L
app/src/main/java/io/legado/app/help/AndroidDeviceBudget.kt:57: Runtime.getRuntime().maxMemory()
app/src/main/java/io/legado/app/help/AndroidDeviceBudget.kt:59: am?.let { runCatching { it.memoryClass }.getOrNull() }
app/src/main/java/io/legado/app/help/AndroidDeviceBudget.kt:60: memoryClass.toLong() * BYTES_PER_MB
app/src/main/java/io/legado/app/help/AndroidDeviceBudget.kt:65: private const val RESERVED_UNKNOWN: Long = -1L
```

纯度闸：`data_scripts/check-core-purity.py` rc=0，2606 个 core .kt 无平台 / androidx 与 ui 反向依赖；两件括号配平（braces/parens/brackets 差值均为 0）。

## ⑤ 缺它时的退化对比

- 缺它（budget = null）：`CoreBootstrap.boot` 不做预算快照非法性留痕；`BudgetPlanner` / `HealthScanPlan` 即使后续被调用，也拿不到设备口径，可用字节与档位裁决无输入。
- 注入后：总内存 / 堆上限来自真机读数；保留字节以未知哨兵交付，`sane=false` 触发 core 保守口径（健康扫描分层抽样、不铺开全库探针），而不是拿一个虚高余量让数据面多装。
- 诚实口径：本单拿到的是「总内存、堆上限为真机值；保留字节为未知」的快照，不是三字段全部实测；待图片解码余量 / 其它模块驻留口径落地后，再把 `reservedBytes` 从哨兵换成政策测算值。

## 「core 现在拿到的预算是不是真的」一句结论

部分为真：`totalMemBytes` 与 `heapLimitBytes` 来自真机内存 API，`reservedBytes` 因无设备读数走未知哨兵并把快照标为不可信；core 据此走保守降级，不会把虚高预算当真值常驻全量数据。

## 二阶三阶影响

- 二阶：预算快照随 App 存活，后续健康扫描 / 档位裁决复用同一份启动快照；`sane=false` 路径已由 `HealthScanPlan` 收口为 SAMPLE 模式，降级口径现成。
- 三阶：若后续接内存压力回调刷新快照，生产者 `snapshot()` 可被重复调用产新实例，不必改 boot 入参面；`memoryClass` 回落路径覆盖 `maxMemory` 不可用的边角设备。
- 反向推演：未在 app 层造第二份内存读数抽象；适配器只产出 core 既有数据类，未扩契约；core 仍零平台依赖，`ActivityManager` 句柄只封在 app 生产者内。

## 反例 / 边界

- 读数失败：ActivityManager 取不到、maxMemory ≤0、memoryClass ≤0 均返 0 哨兵，不抛穿透；缺失留痕 `AppLog.put`。
- 保留未知：`reservedBytes=-1` 不被当作实测余量；core 钳 0 后可用字节 = 堆上限，但 `sane=false` 仍标记快照不可信。
- 低电 / 屏幕档位：定义无字段，本件不取 BatteryManager / Configuration；需要时先扩契约。
- 刷新边界：启动一次快照，运行期内存变化不反映到本快照。
- 待 B 段：保留字节的政策测算口径；内存压力回调刷新；后台 / 切前台重裁档位链路。

## 认知成本

- 新读者入口：先读 `core/data/budget/DeviceBudget.kt` 三字段与钳制 / `sane` 规则，再读 `app/help/AndroidDeviceBudget.kt` 看 API 映射；`HealthScanPlan.kt:107` 看 `sane=false` 的降级出口。
- 命名：`Android*Budget` 表 core 预算数据类的平台生产者，与 `AndroidPersistencePort` / `AndroidPackDiskPort` 体例一致；字段名与 `DeviceBudget` 构造参数逐字对齐。
- 边界记录：保留字节属政策测算而非设备遥测，本单以哨兵 + 保守降级交付，避免在启动块里堆图片缓存 / 模块驻留的复杂测算；该测算随 UI 缓存口径落地后再回填。
