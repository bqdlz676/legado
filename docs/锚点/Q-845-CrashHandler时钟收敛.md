# 锚点卡 · Q-845 CrashHandler 时钟收敛（崩溃时间戳 / 7 天清理截止线 / 两处堆转储文件名毫秒戳 4 处直调系统时钟改经 ClockPort）

> 前置：`core/src/main/java/io/legado/app/core/port/ClockPort.kt:12` 端口 `fun nowMillis(): Long`；生产默认实现 `app/src/main/java/io/legado/app/help/SystemClockPort.kt:17`（直走系统时钟，与被收敛前逐毫秒等价）。本单为 D20 时钟收敛第三批，承接 Q-840 落点表「三、收敛顺序建议」第 2 步的一部分。
> 文件域：`app/src/main/java/io/legado/app/help/CrashHandler.kt`；本单 docs。红线：不改 `TimeUnit.DAYS.toMillis(7)` 窗口值、不改 `heap-dump` / `heap-dump-manually` 文件名前后缀与 `.hprof` 扩展名、不改日志文本格式与排序口径；不碰持久化时间戳清单（`AppWebDav` / `NotebookStore` / `ReplaceAnalyzer` / `Backup` / `Restore` / `LanBackupTransfer`）；不 commit / push；禁本地编译。

## 一、逐字引文（文件::符号）

- `app/src/main/java/io/legado/app/help/CrashHandler.kt:38`：`class CrashHandler(val context: Context) : Thread.UncaughtExceptionHandler`；实例构造签名零变化，全仓唯一构造点 `app/src/main/java/io/legado/app/App.kt:78` `CrashHandler(this)` 零改动。
- `app/src/main/java/io/legado/app/help/CrashHandler.kt:99`：`private val clock: ClockPort = SystemClockPort`；时钟持有在 `companion object` 内（伴生函数可被静态调用、无实例，构造尾参对伴生不可见），4 处取时共用同一时钟源。
- `app/src/main/java/io/legado/app/help/CrashHandler.kt:157`：`val timestamp = clock.nowMillis()`；崩溃记录时间戳，随崩溃日志落缓存目录。
- `app/src/main/java/io/legado/app/help/CrashHandler.kt:172`：`val exceedTimeMillis = clock.nowMillis() - TimeUnit.DAYS.toMillis(7)`；7 天前崩溃日志清理截止线。
- `app/src/main/java/io/legado/app/help/CrashHandler.kt:194`：`"heap-dump-manually-${clock.nowMillis()}.hprof"`；手动堆转储文件名毫秒戳。
- `app/src/main/java/io/legado/app/help/CrashHandler.kt:197`：`"heap-dump-${clock.nowMillis()}.hprof"`；自动堆转储文件名毫秒戳。

## 二、机械判据（≥5，全部可被 grep / lint 命中）

1. **文件内系统时钟直调零命中**：`grep -n "System.currentTimeMillis" app/src/main/java/io/legado/app/help/CrashHandler.kt` → 退出码 1（零命中，含注释表述亦不出现该字样）；全仓唯一保留的直调点仍为 `app/src/main/java/io/legado/app/help/SystemClockPort.kt:19`。
2. **时钟持有与引用齐备**：`grep -n "private val clock: ClockPort = SystemClockPort" CrashHandler.kt` 命中 `:99`（1 行）；`grep -n "clock.nowMillis()" CrashHandler.kt` 命中 `:157` / `:172` / `:194` / `:197`（4 处），与原 4 处直调点一一对应。
3. **端口 import 齐备、默认实现同包免 import**：`grep -n "import io.legado.app.core.port.ClockPort" CrashHandler.kt` 命中 `:14`；`SystemClockPort` 与本文件同包 `io.legado.app.help`，无需 import；无 internal 符号 import、无内联 8 位十六进制色值。
4. **窗口 / 文件名模板 / 比较方向零改动**：`grep -n "TimeUnit.DAYS.toMillis(7)\|heap-dump-manually\|heap-dump-\|\.hprof\|lastModified() <" CrashHandler.kt` 命中既有窗口值、前后缀、扩展名与 `<` 比较方向；数值、字面量、方向未改。
5. **公开签名零变化**：类声明仍为 `class CrashHandler(val context: Context)`，未追加构造参数；全仓构造调用点仅 `App.kt:78` 一处；伴生函数 `saveCrashInfo2File` / `doHeapDump` 签名与可见性未改；静态调用方 `app/src/main/java/io/legado/app/utils/RegexExtensions.kt:84` `CrashHandler.saveCrashInfo2File(exception)` 不受影响。
6. **门禁实跑**：`python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/help/CrashHandler.kt` PASS；`python3 data_scripts/check-ext-imports.py` 单文件 PASS；文件 206 行 ≤600。
7. **同源自查**：记录时间戳（`:157`）、清理截止线（`:172`）、两处文件名毫秒戳（`:194` / `:197`）均消费伴生对象内同一个 `clock`；不存在「记录走系统时钟、清理走注入时钟」的分裂源。

## 三、口径与取舍

- **复用既有端口，不另造抽象**：持 `private val clock: ClockPort = SystemClockPort`，与 Q-840 `CacheManager` / Q-844 三 object 同一范式；未新增第二套时钟接口。
- **时钟为何挂伴生对象而非构造尾参**：`saveCrashInfo2File` / `doHeapDump` 位于伴生对象，且被静态调用（`RegexExtensions.kt:84` 不经实例）；Kotlin 伴生成员不可读实例构造参数，尾参在此路径不可见、属死代码。故按「object 内持有」分支落伴生对象，实例类体无取时调用点。
- **为什么这 4 处可以注入**：崩溃日志 / 堆转储均落外部缓存目录（`externalCacheDir` / `externalCache`），时间戳不入库、不跨端交换、不参与持久化数据排序；时钟换成固定实现只影响日志命名与清理阈值，不破坏旧数据兼容。
- **本单不补单测的理由（见修复报告 §六）**：路径依赖 `appCtx.externalCacheDir` / SAF `FileDoc` / `Debug.dumpHprofData`，纯 JVM 环境无法构造可写缓存目录与堆转储出口；可测的时钟口径（截止线减法、文件名拼接格式）由默认实现逐毫秒等价保证，固定时钟用例留待后续可注入装配点统一补。

## 四、兜底边界

- 固定时钟下新写日志不被误删：记录时间戳与清理截止线同源，测试固定时钟不会出现「刚写的日志立刻被判 7 天前」；推演见修复报告「自查反例」节第 1 条。
- 备份路径未配置 / 缓存目录不可列 / 文件句柄被占时，走既有 `catch (_: Exception)` 与 `kotlin.runCatching` 早退分支，本单未碰这些兜底路径。
- 持久化时间戳清单与 `LanBackupTransfer.kt` 其余在途分片不在本单文件域；落点表保留高风险标注，另单处理。
