锚点卡：docs/锚点/Q-845-CrashHandler时钟收敛.md
任务号: Q-845
线=功能 F（只做时钟依赖收敛，不改日志格式、不改清理窗口、不改文件名模板；禁改配色 / 间距 / 动效）
改动文件: `app/src/main/java/io/legado/app/help/CrashHandler.kt`；`docs/实现-D20时钟收敛落点表-2026-12-01.md`；`docs/锚点/Q-845-CrashHandler时钟收敛.md`；本单报告；`docs/派单队列.md`；`docs/派单台账.md`。
未验证项: 未本地编译、未跑 JVM 单测、未真机运行；编译 / 运行期 / 组合期真值以云端 CI 为准；本单未 commit / push（开工基线 HEAD `ef891035`；生产件与本单 docs 仍在工作区，未暂存）。

## 总结论

**有条件通过（编译 / 运行期真值待云端 CI）**：承接 Q-840 落点表「三、收敛顺序建议」第 2 步的一部分，`CrashHandler.kt` 内 4 处直调系统时钟全部改经 `ClockPort.nowMillis()` 取时；时钟持有在 `companion object` 内（伴生函数可被静态调用、无实例，构造尾参对伴生不可见），4 处取时共用同一时钟源。公开签名零变化、全仓唯一构造点 `App.kt:78` 零改动。默认实现直走系统时钟，与被收敛前逐毫秒等价；7 天清理窗口值、文件名前后缀与 `.hprof` 扩展名、日志文本格式与排序口径、`<` 比较方向一律未改。kotlin-syntax-lint PASS；check-ext-imports PASS；文件内系统时钟直调零命中（退出码 1）。

## 一、任务与范围

已落地背景（任务书给定，不重新论证）：`core/src/main/java/io/legado/app/core/port/ClockPort.kt:12` 有端口 `fun nowMillis(): Long`；`app/src/main/java/io/legado/app/help/SystemClockPort.kt:17` 已是 app 侧唯一默认实现（`object SystemClockPort : ClockPort`，`:19` 直走系统时钟，行为与改造前逐毫秒等价）。已收敛批次：Q-840（commit `fd8e1752`，4 件）、Q-844（commit `e69c69d3`，3 件低风险）。本单照抄同一做法：`private val clock: ClockPort = SystemClockPort` + 调用点改 `clock.nowMillis()`，不另造抽象。

本单文件域（只做这 1 个文件 / 4 处，其余一律不碰）：
1. `app/src/main/java/io/legado/app/help/CrashHandler.kt:151`（崩溃记录时间戳，随日志落缓存目录）
2. `app/src/main/java/io/legado/app/help/CrashHandler.kt:165`（7 天清理截止线）
3. `app/src/main/java/io/legado/app/help/CrashHandler.kt:186`（手动堆转储文件名时间戳）
4. `app/src/main/java/io/legado/app/help/CrashHandler.kt:188`（自动堆转储文件名时间戳）

明确不做（越界即判废）：`AppWebDav.kt`、`bubble/NotebookStore.kt`、`ReplaceAnalyzer.kt`、`storage/Backup.kt`、`storage/Restore.kt`、`storage/LanBackupTransfer.kt` 六件持久化 / 跨端时间戳一行未动；未改 `TimeUnit.DAYS.toMillis(7)` 窗口值；未改 `heap-dump` / `heap-dump-manually` 文件名前后缀与 `.hprof` 扩展名；未改日志文本格式与排序口径。`:158` `val time = format.format(Date())`（`yyyy-MM-dd-HH-mm-ss` 日期串）不在任务书点名的 4 处内，原样保留，未一并收敛。

硬约束：公开签名语义不变；不 import internal 符号；不内联 8 位十六进制色值；单文件 ≤600 行（改前 197 行，改后 206 行）；禁本地编译（不跑 gradlew / gradle / javac / kotlinc）；不 commit 不 push。

## 二、持有方式：时钟落伴生对象，不挂实例构造尾参

| 项 | 结论 | 证据 |
|---|---|---|
| 类形态 | `class CrashHandler(val context: Context) : Thread.UncaughtExceptionHandler`（`CrashHandler.kt:38`） | 改前 HEAD 原文 `:37`，改后 `:38` |
| 取时调用点位置 | 4 处全部位于 `companion object` 内的 `saveCrashInfo2File` / `doHeapDump` 两个伴生函数 | 改后 `:138` / `:187` |
| 静态调用方 | `app/src/main/java/io/legado/app/utils/RegexExtensions.kt:84` `CrashHandler.saveCrashInfo2File(exception)` 不经实例直调伴生函数 | grep 原文见 §五 |
| 构造调用点 | 全仓仅 `app/src/main/java/io/legado/app/App.kt:78` `CrashHandler(this)` 一处 | grep 原文见 §五 |
| 持有声明 | `companion object` 内 `:99` `private val clock: ClockPort = SystemClockPort` | 改后原文 |

**为什么不挂构造尾参**：任务书备选分支为「class 加构造尾参 / object 内持有」。本件虽是 class，但 4 处消费点全在伴生对象，且伴生函数存在静态调用路径；Kotlin 伴生成员不可读实例构造参数，尾参在伴生函数内不可见，属死代码。故按「object 内持有」分支落伴生对象，与 Q-840 `CacheManager`（object 私有时钟）同一范式。实例类体（`mDefaultHandler` / `uncaughtException` / `shouldAbsorb` / `handleException`）无取时调用点，无需实例时钟。

- import：`CrashHandler.kt:14` `import io.legado.app.core.port.ClockPort`；`SystemClockPort` 与本文件同包 `io.legado.app.help`，无需 import 默认实现。
- 公开签名：类构造仍只收 `context: Context`；伴生函数 `saveCrashInfo2File(ex: Throwable)`、`doHeapDump(manually: Boolean = false)` 签名与可见性未改；`App.kt:78` 构造点零改动。

## 三、逐处「原调用 → 新调用」对照

### 3.1 崩溃记录时间戳

- 原调用（`CrashHandler.kt:151`，改前 HEAD 原文）：
  `val timestamp = System.currentTimeMillis()`
- 新调用（`CrashHandler.kt:157`，改后原文）：
  `val timestamp = clock.nowMillis()`
- 上方注释（`:156`，原文）：`// 时间敏感点：崩溃记录时间戳，随崩溃日志落缓存目录；与清理截止线、堆转储文件名毫秒戳同源，epoch 毫秒口径不改。`
- 等价性：取值由系统时钟直调改为端口；默认实现 `SystemClockPort.nowMillis()` 返回值即原系统时钟 epoch 毫秒，逐毫秒等价。下游文件名 `crash-$time-$timestamp.log`（`:159`）拼接形态未改；`$time` 日期串来自 `:158 Date()`，本单未碰。
- 为什么是时间敏感点 / 为什么可注入：此处给本次崩溃落一个记录时刻，供日志命名与后续清理比较；日志落外部缓存目录、不入库、不跨端交换，换固定时钟只影响命名毫秒戳，不破坏旧数据兼容。

### 3.2 7 天清理截止线

- 原调用（`CrashHandler.kt:165`，改前 HEAD 原文）：
  `val exceedTimeMillis = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(7)`
- 新调用（`CrashHandler.kt:172`，改后原文）：
  `val exceedTimeMillis = clock.nowMillis() - TimeUnit.DAYS.toMillis(7)`
- 上方注释（`:171`，原文）：`// 时间敏感点：7 天前崩溃日志清理截止线；窗口值 TimeUnit.DAYS.toMillis(7) 与比较方向 < 不改，与记录时间戳同源。`
- 等价性：被减数改端口取值；减法另一端 `TimeUnit.DAYS.toMillis(7)` 窗口值未改；下游 `it.lastModified() < exceedTimeMillis`（`:174`）比较方向 `<` 未改。
- 为什么是时间敏感点 / 为什么可注入：此处以当前时刻减 7 天作为过期日志删除截止线；纯本地缓存目录清理，时间戳不入库，时钟可注入。与 3.1 记录时间戳必须同源（反例推演见 §四第 1 条）。

### 3.3 手动堆转储文件名毫秒戳

- 原调用（`CrashHandler.kt:186`，改前 HEAD 原文）：
  `"heap-dump-manually-${System.currentTimeMillis()}.hprof"`
- 新调用（`CrashHandler.kt:194`，改后原文）：
  `"heap-dump-manually-${clock.nowMillis()}.hprof"`
- 上方注释（`:193`，原文）：`// 时间敏感点：手动堆转储文件名毫秒戳；前后缀与 .hprof 扩展名不改，毫秒段与记录时间戳同源。`
- 等价性：仅模板内毫秒段取值改端口；前缀 `heap-dump-manually-`、连接符 `-`、扩展名 `.hprof` 字面量未改。
- 为什么是时间敏感点 / 为什么可注入：文件名唯一性依赖毫秒段区分多次手动转储；堆转储落外部缓存目录，不入库。

### 3.4 自动堆转储文件名毫秒戳

- 原调用（`CrashHandler.kt:188`，改前 HEAD 原文）：
  `"heap-dump-${System.currentTimeMillis()}.hprof"`
- 新调用（`CrashHandler.kt:197`，改后原文）：
  `"heap-dump-${clock.nowMillis()}.hprof"`
- 上方注释（`:196`，原文）：`// 时间敏感点：自动堆转储文件名毫秒戳；前后缀与 .hprof 扩展名不改，毫秒段与记录时间戳同源。`
- 等价性：仅模板内毫秒段取值改端口；前缀 `heap-dump-`、扩展名 `.hprof` 字面量未改。
- 为什么是时间敏感点 / 为什么可注入：同 3.3，OOM 自动转储出口；与手动出口共用同一 `clock`。

## 四、窗口 / 文件名模板零改动证明（grep 原文）

- 窗口值：`grep -n "TimeUnit.DAYS.toMillis(7)" CrashHandler.kt` 仍命中 `:172`，字面量 `7` 未改；未引入新的天 / 小时常量。
- 文件名模板：`grep -n "heap-dump-manually\|heap-dump-\|\.hprof" CrashHandler.kt` 命中 `:194` / `:197`，前缀 `heap-dump-manually-`、`heap-dump-` 与 `.hprof` 扩展名逐字保留；模板结构 `前缀-${毫秒段}.hprof` 未改。
- 比较方向：`grep -n "lastModified() <" CrashHandler.kt` 命中 `:174`，仍为 `<`，未改成 `<=` / `>`。
- 日志文本格式：`crash-$time-$timestamp.log`（`:159`）拼接顺序、`SimpleDateFormat("yyyy-MM-dd-HH-mm-ss")`（`:133`）格式串未改；堆栈写入 `writeText(crashLog)` 路径未改。
- 排序口径：本文件未按时间戳做内存排序；清理仅按 `lastModified() < cutoff` 过滤，比较基准与方向未改。

## 五、自查反例（改坏推演与边界）

1. **反例（任务书点名）：只改 `:151` 记录时间戳、不改 `:165` 清理截止线，测试固定时钟下新写日志会被立刻判过期删除。**
   - 推演：设测试注入固定时钟 `FixedClock(now = T0)`。若记录侧改走端口（`timestamp = T0`），清理截止线仍直调系统时钟（`cutoff = System.currentTimeMillis() - 7d`，设系统时刻 `Tsys` 且 `Tsys > T0 + 7d`，例如测试机时钟快于固定基准）。新日志文件写入后 `lastModified() ≈ T0`（文件系统落盘时刻取系统时钟），清理判定 `lastModified() < cutoff = Tsys - 7d`；当 `T0 < Tsys - 7d` 成立，刚写入的日志即落入过期区间被 `it.delete()` 删除。反向分裂（记录走系统、清理走固定）则会把 7 天前的旧日志长期保留、清理不收敛。
   - 结论：记录时间戳与清理截止线必须同一时钟源。本单 4 处全部消费伴生对象内同一个 `clock`，两侧不存在分裂；默认生产实现下两端本就同走系统时钟，等价性不变。改坏推演：若把 `clock` 拆成两个分别注入的成员，上述分裂即复现——本单未拆，单一 `:99` 持有。
2. **反例：文件名毫秒戳与记录时间戳不同源会怎样。** 若堆转储文件名走系统时钟、日志记录时间戳走端口，同一轮崩溃产生的日志名毫秒戳与转储名毫秒戳分属两个时刻基准，事后按毫秒戳对齐「哪次崩溃对应哪份 dump」会错位。本单 3.3 / 3.4 与 3.1 同源；生产默认实现下为同一真实时刻，对齐口径不变。
3. **边界：固定时钟下清理阈值不推进。** 测试若注入永不推进的固定时钟，`cutoff` 不后退，旧日志暂不被清理；这是时钟可注入的预期后果，生产默认时钟真实推进，7 天回收行为不变。固定时钟也不会误删新文件：截止线随固定基准恒定，新文件 `lastModified` 不小于该基准。
4. **边界：时钟回拨 / 纪元口径。** 三处比较 / 命名对象均为 epoch 毫秒；端口口径仍为 epoch 毫秒（`ClockPort.kt:11` 注释），未改纪元、未改单位。改坏推演：若误用单调时钟或秒级口径，旧文件时间戳会被误判陈旧或永不过期——本单端口实现未发生此类替换。
5. **边界：备份路径未配置 / 缓存目录不可列 / 文件句柄被占。** 日志写 SAF 目录走 `catch (_: Exception) {}`（`:167`）；缓存目录清理与兜底写入走 `kotlin.runCatching { ... }`（`:169`）；目录 `listFiles()?.forEach` 空集合自然跳过。本单未碰这些早退与兜底分支，目录不可用时行为与改造前一致。
6. **边界：并发可见性。** 崩溃处理发生在未捕获异常线程；`clock` 端口调用是纯函数、无锁外副作用；取值位置与原调用行位置一一对应，未把时钟取值缓存到成员变量造成过时基准。

## 六、grep 证据（真实输出，退出码随行）

文件内系统时钟直调零命中：

```
$ grep -n "System.currentTimeMillis" app/src/main/java/io/legado/app/help/CrashHandler.kt
（退出码 1，零命中）
```

时钟持有与消费接线：

```
$ grep -n "private val clock: ClockPort = SystemClockPort\|clock.nowMillis()" app/src/main/java/io/legado/app/help/CrashHandler.kt
99:        private val clock: ClockPort = SystemClockPort
157:            val timestamp = clock.nowMillis()
172:                    val exceedTimeMillis = clock.nowMillis() - TimeUnit.DAYS.toMillis(7)
194:                "heap-dump-manually-${clock.nowMillis()}.hprof"
197:                "heap-dump-${clock.nowMillis()}.hprof"
```

端口 import 与默认实现同包：

```
$ grep -n "import io.legado.app.core.port.ClockPort" app/src/main/java/io/legado/app/help/CrashHandler.kt
14:import io.legado.app.core.port.ClockPort
```

构造调用点（全仓唯一，公开签名零变化）：

```
$ grep -rn "CrashHandler(" app/src/main --include=*.kt
app/src/main/java/io/legado/app/App.kt:78:        CrashHandler(this)
app/src/main/java/io/legado/app/help/CrashHandler.kt:38:class CrashHandler(val context: Context) : Thread.UncaughtExceptionHandler {
```

静态调用方（不经实例）：

```
$ grep -n "saveCrashInfo2File" app/src/main/java/io/legado/app/utils/RegexExtensions.kt
84:                        CrashHandler.saveCrashInfo2File(exception)
```

本单生产件 diff 统计（仅限本单文件；工作区内其余 docs / 脚本 / `LanBackupTransfer.kt` 等改动为他人在途，本单未碰）：

```
$ git diff --numstat -- app/src/main/java/io/legado/app/help/CrashHandler.kt
13	4	app/src/main/java/io/legado/app/help/CrashHandler.kt
```

剩余落点实测（改后现场）：

```
$ grep -rn "System.currentTimeMillis()" app/src/main/java/io/legado/app/help | wc -l
14
```

其中 `SystemClockPort.kt` 本体 3 命中（1 代码 `:19` + 2 注释 `:8` / `:14`）；业务代码剩余 6 文件 / 11 处：`AppWebDav.kt` 2、`bubble/NotebookStore.kt` 1、`ReplaceAnalyzer.kt` 1、`storage/Backup.kt` 4、`storage/LanBackupTransfer.kt` 2、`storage/Restore.kt` 1。注：`LanBackupTransfer.kt` 内存态会话两处（:122 / :428）已由并发单 Q-846 接 `clock`，:194 / :202 描述符缺省参数 2 处未改；本单未碰该文件；持久化高风险清单按原样保留在落点表。

### 6.1 自检脚本原文（实跑输出，退出码随行）

```
$ python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/help/CrashHandler.kt
KOTLIN-LINT: PASS（1 个文件）
rc=0
```

```
$ python3 data_scripts/check-ext-imports.py app/src/main/java/io/legado/app/help/CrashHandler.kt
✓ 扩展函数 import 齐全
rc=0
```

```
$ python3 data_scripts/check-problem-finding.py
INFO 历史豁免 6 份（F8 落地前首现，不要求「新发现问题」节）：修复-B1-死代码直删.md、修复-仲裁来源校验与断言桩.md、验收-B25-超时态回读.md、验收-D2-O2O3下游消费与口径修正.md、验收-仲裁来源门禁.md、验收-名物槽装配.md
PROBLEM-FINDING: PASS（现行通过 206 份 / 历史豁免 6 份 / 基线豁免 0 份 / 判红 0 份）
rc=0
```

```
$ python3 data_scripts/check-queue-ledger.py
QUEUE-LEDGER: PASS（主表 84 行结构/状态/四要素/双源一致）
rc=0
```

```
$ python3 data_scripts/check-report-fields.py docs/修复-Q-845-CrashHandler时钟收敛.md
PASS docs/修复-Q-845-CrashHandler时钟收敛.md
REPORT-FIELDS: PASS（1 份，0 份不合格）
rc=0
```

```
$ python3 data_scripts/check-anchor-card.py docs/修复-Q-845-CrashHandler时钟收敛.md
── docs/修复-Q-845-CrashHandler时钟收敛.md  → PASS
汇总: PASS=1 FAIL=0（共 1 份）
rc=0
```

附：无 internal 符号 import、无内联 8 位十六进制（`grep -n "internal\|0x[0-9a-fA-F]\{8\}"` 退出码 1 零命中）；文件 206 行 ≤600。

## 七、单测取舍（逐件说明，非一句「无需测试」）

1. `saveCrashInfo2File`：**需要但留后**。路径依赖 `appCtx.externalCacheDir`、SAF `FileDoc.fromUri` / `createFileIfNotExist` / `writeText` 与 `AppConfig.backupPath` 配置，纯 JVM 环境造不出可写缓存目录；仓内亦无该处理器的 JVM 测试基座。可脱离 Android 验证的口径只有「截止线 = 基准时刻 - 7 天」减法与文件名拼接格式，已由默认实现逐毫秒等价保证、§四格式证明锁定。后续补测需先把目录根 / 文件写入抽成端口，再用固定时钟锁定「陈旧日志删 / 新日志留」两分支〔凭据：已入队台账 Q-845〕；本单不为此抽端口（越界）〔凭据：已入队台账 Q-845〕。
2. `doHeapDump`：**需要但留后**。出口是 `Debug.dumpHprofData(absolutePath)`（Android 调试 API），目录根经 `appCtx.externalCache` 懒加载，纯 JVM 不可执行；可测口径仅文件名拼接模板（前缀 + 毫秒段 + `.hprof`），本单未改模板。后续随缓存目录端口抽象一并补固定时钟用例。
- 共性理由：本件是崩溃兜底链路，状态依赖 Android 运行时与外部存储；本单只做时间源依赖收敛，不连带抽运行时端口（避免扩大战场）。时钟可注入的价值在后续装配点替换实现时兑现。

## 八、二阶三阶影响

- **直接效果**：崩溃日志时间戳、7 天清理截止线、两处堆转储文件名毫秒戳的取时收口到 `ClockPort`；生产行为等价（默认实现 = 系统时钟）。
- **连带影响**：未改动任何公开方法签名、返回类型或默认实参；唯一构造点 `App.kt:78` 不传时钟即走默认 `SystemClockPort`；静态调用方 `RegexExtensions.kt:84` 无感。实例类体与伴生对象之间无新增依赖方向。
- **用户行为 / 复杂度 / 维护成本**：用户无感（时间源等价）；复用 Q-840 / Q-844 已立的「端口消费方持私有 clock」范式，未新增第二套抽象、未加新领域概念。
- **三阶推演**：后续装配点若把默认时钟换成可观测 / 可模拟实现，本件清理判定与命名逻辑无需再改；4 处时间戳均不落库，不存在旧数据纪元兼容问题。反之，若后续要补固定时钟测试，伴生对象内私有 `clock` 是唯一需在测试侧可见化的点（届时按 Q-840 `fetchStart` private→internal 先例处理，本单不预先可见化）。

## 九、认知成本

- 接手者需知道的约定与前两批一致：help 层端口消费方持 `private val clock: ClockPort = SystemClockPort`；测试固定时钟在测试件私有声明（参考 `core/src/test/java/io/legado/app/core/port/ClockPortTest.kt`）。
- 本件特有一点值得命名澄清：`clock` 挂在伴生对象而非构造参数，原因是消费点在伴生函数且存在静态调用；报告 §二与锚点卡「口径与取舍」已写明，避免下任误以为漏挂构造尾参。
- 遗留认知债：缓存目录根 / 文件写入 / 堆转储出口仍未抽端口，可测性债挂后续单，见 §十二。

## 十、未验证项

- 未本地编译、未跑 JVM 单测（禁本地编译红线）；本件是否在 CI 组装级编译通过、既有崩溃捕获 / 堆转储回归是否绿，待云端 CI 判定。
- 未真机运行；7 天日志回收、手动 / 自动堆转储命名与落盘的运行期表现未上设备复核。
- 未跑 `check-orphan-entries.py`：本单未新增 `fun` / `class` / `object` 符号（仅既有伴生对象内新增一个私有 `clock` 属性），不构成新公开入口。

## 十一、守则回执

- 指纹（实跑 `python3 data_scripts/check-onboarding.py --emit` 现取，磁盘复算一致）：docs/机制-总控必读.md=87ee0e769078；docs/机制-子代理必读.md=393f2d9f249f；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43
- 逐字引用 1：「**禁 git 写操作**：不许 add/commit/push/revert/checkout——提交由总控统一做。」（docs/机制-子代理必读.md:13）
- 逐字引用 2：「**文件域独占**：只碰任务书白名单里的文件；工作区里别人未提交的改动（`git status` 里不是你的）**不许删、不许改、不许提交**。」（docs/机制-子代理必读.md:15）
- 逐字引用 3：「**grep 回证**：每一处改动后用 `grep -n` 贴出真实输出（证明代码真的写入、证明旧符号真的清零）。没贴 grep 的改动视为未改。」（docs/机制-子代理必读.md:20）
- 逐字引用 4：「**Kotlin 语法预检必跑**：`python3 data_scripts/kotlin-syntax-lint.py <你的文件>` 必须 PASS。」（docs/机制-子代理必读.md:73）
- 适用条款：子代理必读 §0 禁 git 写操作（本单未 add / commit / push）；子代理必读 §0 文件域独占（只碰白名单 1 生产件 + 本单 docs + 落点表 + 队列台账，未删改工作区他人在途改动，含 `LanBackupTransfer.kt`）；子代理必读 §0 禁本地编译（未跑 gradle / kotlinc / javac / 单测）；子代理必读 §1 证据链（before / after 对照 + grep 真实输出 + 未验证项显式声明）；子代理必读 §7.1 Kotlin 语法预检必跑；子代理必读 §7.2 单文件 ≤600 行（206）；子代理必读 §7.3 删改前 sweep（本批无删除符号，仅时间源切换）；子代理必读 §6 跨模块问题入交接节不动手（持久化清单另单）。

## 十二、新发现问题

1. **状态：已入队**。剩余 6 文件 / 11 处系统时钟直调待后续单收敛，落点、语义、改法、风险分级与持久化标注见 `docs/实现-D20时钟收敛落点表-2026-12-01.md`；其中持久化 / 跨端时间戳（`AppWebDav.kt:300` / `:375`、`NotebookStore.kt:33`、`ReplaceAnalyzer.kt:32`、`Backup.kt:322` / `:464`、`LanBackupTransfer.kt:185` / `:193`、`Restore.kt:222`）迁移风险高，需单独成单并带旧数据兼容核对。
2. **状态：已入队**。`LanBackupTransfer.kt:194` / `:202` 描述符有效期校验缺省参数 2 处仍直调系统时钟（跨端交换格式，高风险）；内存态会话两处（:122 / :428）已由并发单 Q-846 接 `clock`，本单未介入该文件。
3. **状态：待裁**。`CrashHandler` 缓存目录根（`externalCacheDir` / `externalCache`）、SAF 写入、`Debug.dumpHprofData` 运行时依赖尚未抽象成端口，固定时钟 JVM 测试无从附着；是否在后续单抽目录 / 写入端口，需总控按测试价值排期。
4. **状态：已闭环**。本单 `CrashHandler.kt` `System.currentTimeMillis` 代码面与注释面零命中（grep 退出码 1）；全仓唯一保留的系统时钟直调点为 `SystemClockPort.kt:19` 默认实现本体。
5. **状态：已处置**。落点表中 `CrashHandler.kt` 已标注「已收敛（Q-845）」，剩余处数按改后实测更新为 6 文件 / 11 处，持久化高风险清单原样保留；队列与台账各追加 Q-845 一行，状态 DONE-待验。
