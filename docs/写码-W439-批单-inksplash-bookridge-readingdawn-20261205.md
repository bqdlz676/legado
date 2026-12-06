# 写码报告 W-439 · 批单一单三包（墨溅 / 书脊棱 / 晨读）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{inksplash,bookridge,readingdawn}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`；未 import core/host 其他任何子包。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1390：
  - 包 A `core/src/main/java/io/legado/app/core/host/inksplash/`：`InksplashModel.kt`（64）、`InksplashHost.kt`（210）、`InksplashStats.kt`（35）；测试 `core/src/test/java/io/legado/app/core/host/inksplash/InksplashHostTest.kt`（144，13 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/bookridge/`：`BookridgeModel.kt`（72）、`BookridgeHost.kt`（225）、`BookridgeStats.kt`（35）；测试 `core/src/test/java/io/legado/app/core/host/bookridge/BookridgeHostTest.kt`（134，12 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/readingdawn/`：`ReadingdawnModel.kt`（75）、`ReadingdawnHost.kt`（211）、`ReadingdawnStats.kt`（40）；测试 `core/src/test/java/io/legado/app/core/host/readingdawn/ReadingdawnHostTest.kt`（145，13 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库、`kotlin.math`（A 用 `floor`、B 用 `min`）与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / `kotlin.reflect` / 系统时钟调用（三包均不读取墙钟，Host 内无 `System.currentTimeMillis`）。
- 单文件物理行 ≤225（硬顶 600）；每包 `@Test` ≥11，合计 38 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录、`core/text/layout`、`core/bubble`、`core/chronicle`、`app/src/main/java/io/legado/app/help/artifact`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 墨溅（inksplash）

公开签名：
- `data class Splotch(radiusMm: Float, angleDeg: Float)`（InksplashModel.kt:15）
- `data class InksplashState(splotches: List<Splotch>, spreadDeg: Float)`（InksplashModel.kt:26）
- `sealed interface InksplashEvent`：`Splash(power, roughness)` / `Reset`（InksplashModel.kt:33、37）
- `enum class InksplashMark { PLAIN, CLAMPED, IDEMPOTENT, REJECTED, INVALID }`（InksplashModel.kt:44）
- `enum class InksplashStage { Ready, Degraded, Empty, Failed }`（InksplashModel.kt:63）
- `class InksplashHost`：`dispatch(event): InksplashState`；可读 `state / stage / reason / lastMark / stats`（InksplashHost.kt:66、71、75、79、83）
- `data class InksplashStats(eventTotal, rejectedCount, invalidCount, clampedCount, idempotentCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（InksplashStats.kt:12、23、33）

判据编号 ↔ 落点 `文件:行`：
- 判据①（power / roughness 各钳到 [0, 1]，越界各计 clamped）：InksplashHost.kt:134 `power.coerceIn`；InksplashHost.kt:138 `roughness.coerceIn`；InksplashHost.kt:135-140 双向越界逐字段判定；InksplashHost.kt:160-162 计入 `clampedCount`；区间常量 InksplashHost.kt:26-30。
- 判据②（溅点数 = 3 + floor(power×6)，恒在 [3, 9]）：InksplashHost.kt:146-147 取整并防御性钳到 [3, 9]；基数 / 上限常量 InksplashHost.kt:32-38。
- 判据③（半径 = 0.3 + power×roughness×1.2，钳到 [0.3, 1.5]）：InksplashHost.kt:149-150 公式与钳制；半径常量 InksplashHost.kt:53-62。
- 判据④（spreadDeg = 30 + power×90，钳到 [30, 120]；角从 0 均匀分布到 spreadDeg）：InksplashHost.kt:144 扩散角公式与钳制；InksplashHost.kt:151-156 逐点 `spreadDeg × i / (count - 1)` 均匀布点；角常量 InksplashHost.kt:41-50。
- 判据⑤（连续相同 power+roughness 幂等计 idempotent）：InksplashHost.kt:123-130 原始值比对、不改状态、计入 `idempotentCount`；复位清空比对基准 InksplashHost.kt:173-174。
- 判据⑥（三态 Ready/Degraded(有 clamped)/Empty(未落笔)/Failed）：InksplashHost.kt:182-189 `refreshStage`（Empty 优先 → Degraded → Ready）；InksplashModel.kt:63 `InksplashStage`。非有限浮点输入落 Failed（InksplashHost.kt:117-121、200-205）；Failed 分支其余路径按契约四态对称预留。

### 2.2 包 B · 书脊棱（bookridge）

公开签名：
- `data class BookridgeSpec(thicknessMm: Float, volumeNo: Int)`（BookridgeModel.kt:15）
- `data class BookridgeState(spec, ridgeDepth: Float, highlightDp: Float)`（BookridgeModel.kt:27）
- `sealed interface BookridgeEvent`：`SetThickness(v)` / `SetVolume(n)` / `Reset`（BookridgeModel.kt:33、36、39）
- `enum class BookridgeMark { PLAIN, CLAMPED, INVALID, IDEMPOTENT, REJECTED, FAILED_INPUT }`（BookridgeModel.kt:46）
- `enum class BookridgeStage { Ready, Degraded, Empty, Failed }`（BookridgeModel.kt:66）
- `class BookridgeHost`：`dispatch(event): BookridgeState`；可读 `state / stage / reason / lastMark / stats`（BookridgeHost.kt:63、68、72、76、80）
- `data class BookridgeStats(eventTotal, rejectedCount, invalidCount, clampedCount, idempotentCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（BookridgeStats.kt:12、23、33）

判据编号 ↔ 落点 `文件:行`：
- 判据①（thicknessMm 钳到 [8, 80] mm，计 clamped）：BookridgeHost.kt:124 越界判定；BookridgeHost.kt:125 `coerceIn`；BookridgeHost.kt:136-139 计入 `clampedCount`；区间常量 BookridgeHost.kt:26-29。
- 判据②（volumeNo < 1 回落 1，计 invalid）：BookridgeHost.kt:151 非法判定；BookridgeHost.kt:152 回落；BookridgeHost.kt:162-165 计入 `invalidCount`；下限常量 BookridgeHost.kt:32。
- 判据③（ridgeDepth = 2 + min(4, thicknessMm/20)，钳到 [2, 6]）：BookridgeHost.kt:174-175 公式与钳制；深度常量 BookridgeHost.kt:35-47。
- 判据④（highlightDp = 1.5 + volumeNo×0.2，钳到 [1.5, 6]）：BookridgeHost.kt:176-177 公式与钳制；高光常量 BookridgeHost.kt:50-59。
- 判据⑤（同一 (thickness, volumeNo) 幂等计 idempotent）：BookridgeHost.kt:127-131 厚度支路幂等；BookridgeHost.kt:154-158 卷册支路幂等（非法回落不算幂等）；复位清空 BookridgeHost.kt:181-183。
- 判据⑥（三态 Ready/Degraded(有 clamped/invalid)/Empty(未设厚度)/Failed）：BookridgeHost.kt:193-200 `refreshStage`（Empty 优先 → Degraded → Ready）；BookridgeModel.kt:66 `BookridgeStage`。非有限浮点厚度落 Failed（BookridgeHost.kt:119-122、207-212）；Failed 其余路径按契约对称预留。

### 2.3 包 C · 晨读（readingdawn）

公开签名：
- `data class DawnSpec(dawnMinute: Int, nowMinute: Int)`（ReadingdawnModel.kt:15）
- `data class DawnState(spec, warmth: Float, done: Boolean)`（ReadingdawnModel.kt:27）
- `sealed interface ReadingdawnEvent`：`SetDawn(min)` / `Tick(nowMinute)` / `Reset`（ReadingdawnModel.kt:33、37、40）
- `enum class ReadingdawnMark { PLAIN, CLAMPED, WRAPPED, PREDOWN, FINISHED, REJECTED, FAILED_INPUT }`（ReadingdawnModel.kt:47）
- `enum class ReadingdawnStage { Ready, Degraded, Empty, Failed }`（ReadingdawnModel.kt:67）
- `class ReadingdawnHost`：`dispatch(event): DawnState`；可读 `state / stage / reason / lastMark / stats`（ReadingdawnHost.kt:66、71、75、79、83）
- `data class ReadingdawnStats(eventTotal, rejectedCount, invalidCount, clampedCount, wrappedCount, preDawnCount, finishedCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ReadingdawnStats.kt:12、24、36）

判据编号 ↔ 落点 `文件:行`：
- 判据①（dawnMinute 钳到 [240, 660]，计 clamped）：ReadingdawnHost.kt:104 `coerceIn`；ReadingdawnHost.kt:106-112 计入 `clampedCount`；区间常量 ReadingdawnHost.kt:25-28。
- 判据②（nowMinute 归一化到 [0, 1440)，越界取模回绕计 wrapped）：ReadingdawnHost.kt:128 回绕判定；ReadingdawnHost.kt:130 双重取模归一；ReadingdawnHost.kt:157-160 计入 `wrappedCount`；日界常量 ReadingdawnHost.kt:31。
- 判据③（日出后 90 分钟内 warmth 从 0.65 线性降到 0，钳到 [0, 0.65]）：ReadingdawnHost.kt:143-146 线性衰减；ReadingdawnHost.kt:156 防御性钳制；峰值 / 时长常量 ReadingdawnHost.kt:34-43。
- 判据④（nowMinute 早于 dawnMinute 时 warmth 恒 0，计 preDawn）：ReadingdawnHost.kt:135-141 `elapsed < 0` 支路；ReadingdawnHost.kt:139 计入 `preDawnCount`；降级置位 ReadingdawnHost.kt:138。
- 判据⑤（超过 90 分钟置 done=true，计 finished）：ReadingdawnHost.kt:148-154 `elapsed > 90` 支路；ReadingdawnHost.kt:152 计入 `finishedCount`。
- 判据⑥（三态 Ready/Degraded(有 clamped/wrapped/preDawn)/Empty(未设日出)/Failed）：ReadingdawnHost.kt:179-186 `refreshStage`（Empty 优先 → Degraded → Ready）；ReadingdawnModel.kt:67 `ReadingdawnStage`。未设日出时 Tick 被拒（ReadingdawnHost.kt:123-125）；Failed 支路当前事件入口无触发，按契约四态对称预留。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'inksplash|bookridge|readingdawn'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/bookridge
core/src/main/java/io/legado/app/core/host/inksplash
core/src/main/java/io/legado/app/core/host/readingdawn
core/src/test/java/io/legado/app/core/host/bookridge
core/src/test/java/io/legado/app/core/host/inksplash
core/src/test/java/io/legado/app/core/host/readingdawn
```
仓内无其他同名目录；`core/host/` 下既有子目录未触碰。

### 3.2 类名层

命令：
```
grep -rnE "(class|data class|enum class|sealed interface|object)\s+(Splotch|InksplashState|InksplashEvent|InksplashMark|InksplashStage|InksplashHost|InksplashStats|BookridgeSpec|BookridgeState|BookridgeEvent|BookridgeMark|BookridgeStage|BookridgeHost|BookridgeStats|DawnSpec|DawnState|ReadingdawnEvent|ReadingdawnMark|ReadingdawnStage|ReadingdawnHost|ReadingdawnStats)\b" core/src app/src | grep -vE '/host/(inksplash|bookridge|readingdawn)/'
```
输出：0 行（exit 1）。本单新声明类型在三包目录之外无同名 class / object / enum / interface。

### 3.3 符号层

命令：
```
grep -rnE "\b(Splotch|InksplashState|InksplashEvent|InksplashMark|InksplashStage|InksplashHost|InksplashStats|BookridgeSpec|BookridgeState|BookridgeEvent|BookridgeMark|BookridgeStage|BookridgeHost|BookridgeStats|DawnSpec|DawnState|ReadingdawnEvent|ReadingdawnMark|ReadingdawnStage|ReadingdawnHost|ReadingdawnStats)\b" core/src app/src | grep -vE '/host/(inksplash|bookridge|readingdawn)/'
```
输出：0 行（exit 1）。本单新符号在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(inksplash|bookridge|readingdawn)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(inksplash|bookridge|readingdawn)'
```
输出：0 行（exit 1）。`origin/green` 引用存在，本单三包 host 路径在远支中不存在。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：Host / Test 文件头已加显式同包 import（kotlin 允许同包显式 import，编译面无风险）；枚举条目各占一行，规避 lint 对行内逗号条目捕获漏判。

2. core 纯净度（分包 main + test 各一遍，共 6 次）：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/<pkg>
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/<pkg>
```
末行原文（按包顺序）：
```
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
```

3. 孤儿入口清单：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文（默认根摸底）：
```
扫描声明 19 个；无外部引用 0 个：
```
补充：以本单三包 main 目录为根、`--globs "*.kt"` 复扫，扫描声明 18 个、孤儿 18 个——18 个新公开符号暂无生产调用方，属新层未接线预期，待壳层接线单收口（见 §7）。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 26–30、Host 有效行 134–148、Stats 有效行 21–25、Test 有效行 117–127。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`InksplashState` / `BookridgeState` / `DawnState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：落墨溅射点分布接包 A，精装书脊棱深与高光宽度接包 B，清晨阅读色温渐变接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；三包新符号均无仓内重名（§3.2），接线单不需要按全限定名消歧。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 未初始化：包 A 未落笔快照为空清单、扩散角 0，首条 `Splash` 才进 Ready；包 B 未设厚度落 Empty，先到的 `SetVolume` 只登记卷册不脱离 Empty；包 C 未设日出时 `Tick` 被拒、快照保持 Empty。三包全程不留空白态或崩溃路径。
2. 越界与非法输入：包 A 力度 / 粗糙度双向钳到 [0,1]、半径 / 扩散角防御性钳制、非有限（NaN / Infinite）拒入落 Failed；包 B 厚度双向钳到 [8,80]、卷册 <1 回落 1、非有限厚度拒入落 Failed；包 C 日出时刻钳到 [240,660]、当前分钟取模回绕、暖色占比钳到 [0,0.65]。所有归一不抛异常。
3. 时序与幂等：包 A 连续相同 power+roughness 不改状态计 idempotent；包 B 归一后规格完全相同才幂等，卷册非法回落不计幂等；包 C 重复 `SetDawn` 只更新日出时刻、渐变按最近 Tick 重算。`Reset` 对三包均幂等回空，累计统计不清零，避免复位后观测打点丢失。
4. 时钟边界：本单三包状态迁移不依赖任何墙钟；回放测试可构造任意事件序列，Host 内部不读取系统时间。包 C 的「当前分钟」由事件显式传入，天然可重放。
5. 整数与浮点边界：包 B 卷册序号乘高光系数前显式 `toFloat()`，无 Int×Float 混算；包 C 流逝分钟为 Int，衰减比值显式 `toFloat()`；包 A 取整用 `kotlin.math.floor`，力度非负故截断与向下取整一致。
6. 跨日回绕：包 C 当前分钟为负或 ≥1440 时按模回绕到 [0,1440)，回绕后若早于日出仍按 preDawn 支路处理，不产生负暖色。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（Inksplash* / Bookridge* / Readingdawn*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 clamped / idempotent / rejected / invalid，包 B 记 clamped / invalid / idempotent / rejected，包 C 记 clamped / wrapped / preDawn / finished / rejected；对应支路不设的字段不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：38 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。
- 契约偏差记录：
  - 包 B 规格定名 `BookridgeSpec`（派单字面 `RidgeSpec`）：仓内 `app/src/main/java/io/legado/app/help/sim/SimEngine.kt:33` 已有同名 `RidgeSpec`，跨包虽可编译，但类名查重层会命中，故加 Bookridge 前缀消歧；状态定名 `BookridgeState`（派单字面 `RidgeState`）同理避让既有 `core/host/ridgefold/RidgeState`。若验收口径要求字面名一致，需回传调度层裁定。
  - 包 C `invalidCount` 字段为统计契约定齐预留：本包事件输入均为 Int，无非有限浮点路径，该计数恒 0；`fail()` 私有方法为四态对称预留，当前事件入口无触发路径。
  - 包 A 溅点数取整口径采用 `floor(power × 6)`；power 钳后非负，截断取整与向下取整结果一致。
  - 包 C 恰在第 90 分钟边界归衰减支路（warmth=0、done=false），超过 90 分钟才进 finished；若验收口径要求 90 分钟整即结束，需回传裁定。
  - 三包 Failed 分支无事件入口触发，按契约四态对称预留。

## 7. 交接

- 待壳层接线：`InksplashHost` / `BookridgeHost` / `ReadingdawnHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为落墨溅射分布、精装书脊棱高光、晨读色温渐变域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块提示：包 A `Splotch.angleDeg` 按清单下标均匀布点，首点恒 0 度；包 B `RidgeSpec.volumeNo` 越小高光越窄，厚度越大棱越深；包 C `DawnState.done=true` 后暖色恒 0，再次 `Tick` 到日出前会回到 preDawn 支路。

## 8. 回执

域: core/host/{inksplash,bookridge,readingdawn}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W439 | 新建 12 | 测试 38 条 | 判废 0 | 对照组 0
