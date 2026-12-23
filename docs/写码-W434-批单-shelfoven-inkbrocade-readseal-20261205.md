# 写码报告 W-434 · 批单一单三包（书架烘托 / 墨锦织纹 / 读印连印）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{shelfoven,inkbrocade,readseal}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1274：
  - 包 A `core/src/main/java/io/legado/app/core/host/shelfoven/`：`ShelfovenModel.kt`（74）、`ShelfovenHost.kt`（195）、`ShelfovenStats.kt`（33）；测试 `core/src/test/java/io/legado/app/core/host/shelfoven/ShelfovenHostTest.kt`（150，13 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/inkbrocade/`：`InkbrocadeModel.kt`（69）、`InkbrocadeHost.kt`（174）、`InkbrocadeStats.kt`（33）；测试 `core/src/test/java/io/legado/app/core/host/inkbrocade/InkbrocadeHostTest.kt`（133，12 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/readseal/`：`ReadsealModel.kt`（69）、`ReadsealHost.kt`（172）、`ReadsealStats.kt`（33）；测试 `core/src/test/java/io/legado/app/core/host/readseal/ReadsealHostTest.kt`（139，13 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库与 `org.junit`（本单三包未使用 `kotlin.math`）；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / `kotlin.reflect` / 系统时钟调用（三包时间量全部由事件携带，Host 不取系统时钟）。
- 单文件物理行 ≤195（硬顶 600）；每包 `@Test` ≥11，合计 38 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录、`core/text/layout`、`core/bubble`、`core/chronicle`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 书架烘托（shelfoven）

公开签名：
- `data class OvenSpec(elapsedMs: Long, bookCount: Int)`（ShelfovenModel.kt:17）
- `data class OvenState(spec: OvenSpec, glow: Float, settled: Boolean)`（ShelfovenModel.kt:29）
- `sealed interface ShelfovenEvent`：`Enter(atMs, bookCount)` / `Tick(nowMs)` / `Leave` / `Reset`（ShelfovenModel.kt:36）
- `enum class ShelfovenMark { PLAIN, NOOP, CLAMPED, SETTLED, REJECTED }`（ShelfovenModel.kt:51）
- `enum class ShelfovenStage { Ready, Degraded, Empty, Failed }`（ShelfovenModel.kt:69）
- `class ShelfovenHost`：`dispatch(event): OvenState`；可读 `state / stage / lastMark / stats`（ShelfovenHost.kt:46、54、58、62）
- `data class ShelfovenStats(eventTotal, rejectedCount, noopCount, clampedCount, settledCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ShelfovenStats.kt:10、23、33）

判据编号 ↔ 落点 `文件:行`：
- 判据①（未进入时 Tick noop 计 noop）：ShelfovenHost.kt:119-124 未进入分支直接记 `noopCount`、不改快照；标记 NOOP。
- 判据②（elapsedMs = nowMs - atMs；nowMs < atMs 被拒计 rejected）：ShelfovenHost.kt:127 早于进入时刻驳回；ShelfovenHost.kt:129 `elapsedMs = nowMs - atMs`。
- 判据③（glow 600ms 内线性升到 0.45 后保持，钳到 [0, 0.45]）：ShelfovenHost.kt:185 进度 `coerceIn(0f, 1f)`；ShelfovenHost.kt:187 结果 `coerceIn(0f, GLOW_MAX)`；时长常量 ShelfovenHost.kt:27、亮度上限 ShelfovenHost.kt:30。
- 判据④（bookCount 钳到 [0, 200] 计 clamped；亮度 × (1 - bookCount/400)）：ShelfovenHost.kt:97 双向越界判定；ShelfovenHost.kt:99 `coerceIn(BOOK_MIN, BOOK_MAX)`；ShelfovenHost.kt:102 计入 `clampedCount`；ShelfovenHost.kt:186 衰减因子；区间常量 ShelfovenHost.kt:33、36、39。
- 判据⑤（elapsedMs ≥ 600 时 settled=true 计 settled）：ShelfovenHost.kt:131 落定判定；ShelfovenHost.kt:134 跨阈值计入 `settledCount`。
- 判据⑥（四态 Ready / Degraded(有 clamped) / Empty(未进入) / Failed）：ShelfovenHost.kt:166-173 `refreshStage`（Empty 优先 → Degraded → Ready）；ShelfovenModel.kt:69 `ShelfovenStage`。Failed 分支为契约对称预留，当前事件集合内无触发路径。

### 2.2 包 B · 墨锦织纹（inkbrocade）

公开签名：
- `data class BrocadeSpec(weave: String, unitCount: Int)`（InkbrocadeModel.kt:17）
- `data class InkbrocadeState(spec: BrocadeSpec, repeatDensity: Float)`（InkbrocadeModel.kt:28）
- `sealed interface InkbrocadeEvent`：`SetWeave(kind)` / `SetTitleLength(n)` / `Reset`（InkbrocadeModel.kt:34）
- `enum class InkbrocadeMark { PLAIN, INVALID, CLAMPED, KEPT, REJECTED }`（InkbrocadeModel.kt:46）
- `enum class InkbrocadeStage { Ready, Degraded, Empty, Failed }`（InkbrocadeModel.kt:64）
- `class InkbrocadeHost`：`dispatch(event): InkbrocadeState`；可读 `state / stage / lastMark / stats`（InkbrocadeHost.kt:43、50、54、58）
- `data class InkbrocadeStats(eventTotal, rejectedCount, invalidCount, clampedCount, keptCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（InkbrocadeStats.kt:10、23、33）

判据编号 ↔ 落点 `文件:行`：
- 判据①（weave 只允许 云锦 / 宋锦 / 蜀锦 / 素织，其他回落素织计 invalid）：InkbrocadeHost.kt:27 白名单；InkbrocadeHost.kt:87 白名单判定；InkbrocadeHost.kt:88 回落素织；InkbrocadeHost.kt:92-94 计入 `invalidCount` 并置降级。
- 判据②（unitCount = ceil(titleLength/4)；titleLength ≤0 时 unitCount 恒 0 计 rejected）：InkbrocadeHost.kt:116-120 非正长度驳回、单元数清零；InkbrocadeHost.kt:122 `(n + 3) / 4` 整数上取整。
- 判据③（unitCount 钳到 [1, 24] 计 clamped）：InkbrocadeHost.kt:124 `coerceIn(UNIT_MIN, UNIT_MAX)`；InkbrocadeHost.kt:125 越界判定；InkbrocadeHost.kt:127 计入 `clampedCount`；区间常量 InkbrocadeHost.kt:33、36。
- 判据④（repeatDensity = unitCount / 24，恒在 [0,1]）：InkbrocadeHost.kt:165-168 零单元回落 0、否则 `coerceIn(0f, 1f)`；分母常量 InkbrocadeHost.kt:39。
- 判据⑤（SetWeave 保留 unitCount 计 kept）：InkbrocadeHost.kt:91 已排过单元才算保留；InkbrocadeHost.kt:96 计入 `keptCount`。
- 判据⑥（四态 Ready / Degraded(有 invalid/clamped) / Empty(未设锦种) / Failed）：InkbrocadeHost.kt:146-153 `refreshStage`（Empty 优先 → Degraded → Ready）；InkbrocadeModel.kt:64 `InkbrocadeStage`。Failed 分支为契约对称预留，当前事件集合内无触发路径。

### 2.3 包 C · 读印连印（readseal）

公开签名：
- `data class SealDot(index: Int, annotated: Boolean)`（ReadsealModel.kt:17）
- `data class ReadsealState(dots: List<SealDot>, sealGap: Float)`（ReadsealModel.kt:28）
- `sealed interface ReadsealEvent`：`DataReady(chapters, annotatedCount)` / `SetGap(v)` / `Reset`（ReadsealModel.kt:34）
- `enum class ReadsealMark { PLAIN, CLAMPED, MARKED, TRIMMED, REJECTED }`（ReadsealModel.kt:46）
- `enum class ReadsealStage { Ready, Degraded, Empty, Failed }`（ReadsealModel.kt:64）
- `class ReadsealHost`：`dispatch(event): ReadsealState`；可读 `state / stage / lastMark / stats`（ReadsealHost.kt:43、50、54、58）
- `data class ReadsealStats(eventTotal, rejectedCount, clampedCount, markedCount, trimmedCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ReadsealStats.kt:10、23、33）

判据编号 ↔ 落点 `文件:行`：
- 判据①（chapters ≤0 不落印计 rejected）：ReadsealHost.kt:84-89 清空印位、记 `rejectedCount`、落 Empty。
- 判据②（每 3 章一枚印，index 从 0 递增，总量 = ceil(chapters/3)）：ReadsealHost.kt:93 `(chapters + 2) / 3` 整数上取整；ReadsealHost.kt:94-97 序号从 0 递增落印；章距常量 ReadsealHost.kt:27。
- 判据③（有批注章节对应印标 annotated=true 计 marked）：ReadsealHost.kt:96 批注判定；ReadsealHost.kt:99 统计批注印枚数；ReadsealHost.kt:103-106 计入 `markedCount` 并置降级。
- 判据④（sealGap 钳到 [4, 24] dp 计 clamped）：ReadsealHost.kt:128 双向越界判定；ReadsealHost.kt:129 `coerceIn(GAP_MIN, GAP_MAX)`；ReadsealHost.kt:133 计入 `clampedCount`；区间常量 ReadsealHost.kt:33、36。
- 判据⑤（dots 超过 40 枚只保留最后的 40 枚计 trimmed）：ReadsealHost.kt:100 超量判定；ReadsealHost.kt:101 `takeLast(MAX_DOTS)`；ReadsealHost.kt:107-110 计入 `trimmedCount`；容量常量 ReadsealHost.kt:30。
- 判据⑥（四态 Ready / Degraded(有 marked/clamped/trimmed) / Empty(无章) / Failed）：ReadsealHost.kt:151-159 `refreshStage`（Empty 优先 → Degraded → Ready）；ReadsealModel.kt:64 `ReadsealStage`。Failed 分支为契约对称预留，当前事件集合内无触发路径。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'shelfoven|inkbrocade|readseal'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/inkbrocade
core/src/main/java/io/legado/app/core/host/readseal
core/src/main/java/io/legado/app/core/host/shelfoven
core/src/test/java/io/legado/app/core/host/inkbrocade
core/src/test/java/io/legado/app/core/host/readseal
core/src/test/java/io/legado/app/core/host/shelfoven
```
仓内无其他同名目录；`core/host/` 下既有子目录未触碰。

### 3.2 类名层

命令：
```
grep -rnE "(class|data class|enum class|sealed interface|object)\s+(OvenSpec|OvenState|ShelfovenEvent|ShelfovenMark|ShelfovenStage|ShelfovenHost|ShelfovenStats|BrocadeSpec|InkbrocadeState|InkbrocadeEvent|InkbrocadeMark|InkbrocadeStage|InkbrocadeHost|InkbrocadeStats|SealDot|ReadsealState|ReadsealEvent|ReadsealMark|ReadsealStage|ReadsealHost|ReadsealStats)\b" core/src app/src | grep -vE '/host/(shelfoven|inkbrocade|readseal)/'
```
输出：0 行（exit 1）。本单新声明类型在三包目录之外无同名 class / object / enum / interface。

### 3.3 符号层

命令：
```
grep -rnE "\b(OvenSpec|OvenState|ShelfovenEvent|ShelfovenMark|ShelfovenStage|ShelfovenHost|ShelfovenStats|BrocadeSpec|InkbrocadeState|InkbrocadeEvent|InkbrocadeMark|InkbrocadeStage|InkbrocadeHost|InkbrocadeStats|SealDot|ReadsealState|ReadsealEvent|ReadsealMark|ReadsealStage|ReadsealHost|ReadsealStats)\b" core/src app/src | grep -vE '/host/(shelfoven|inkbrocade|readseal)/'
```
输出：0 行（exit 1）。本单新符号在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(shelfoven|inkbrocade|readseal)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(shelfoven|inkbrocade|readseal)'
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
补充：以本单三包 main 目录为根、`--globs '*.kt'` 复扫，扫描声明 18 个、孤儿 18 个——18 个新公开符号暂无生产调用方，属新层未接线预期，待壳层接线单收口（见 §7）。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 27–29、Host 有效行 122–134、Stats 有效行 21、Test 有效行 116–131。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`OvenState` / `InkbrocadeState` / `ReadsealState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：书架页暖光烘托层接包 A，封面织锦底纹接包 B，读完一章的连印带接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；三包新符号均无仓内重名（§3.2），接线单不需要按全限定名消歧。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无源：包 A 未进入时 Tick 空跳不落亮度；包 B 未设锦种时 `SetTitleLength` 可被接受但阶段仍为 Empty，`SetWeave` 未知锦种回落素织不留半初始化锦种；包 C 章数 ≤0 清空印位落 Empty，空书架调印距不崩。全程不留空白态或崩溃路径。
2. 越界与非法输入：包 A 书数双向越界钳制、时钟回拨（nowMs < atMs）驳回；包 B 长度非正驳回、单元数越上限钳制；包 C 批注数超章数向下收敛到章数、印距双向越界钳制、非有限（NaN / Infinite）印距驳回。所有归一不抛异常。
3. 时序与幂等：包 A 重复 `Enter` 以最新进入时刻与书数为准；`Leave` 后 Tick 回到空跳路径；`Reset` 清降级标记但累计统计保留。包 B 换锦种保留既有单元数；重复 `SetTitleLength` 按新长度重算。包 C 重复 `DataReady` 整体重建印位；`SetGap` 幂等覆盖。
4. 快照回退：三包 `Reset` 均回到初始快照；累计统计不清零，避免复位后观测打点丢失。
5. 时钟边界：包 A 的 elapsedMs 完全由事件携带的 `atMs / nowMs` 相减得到，Host 内部不读取系统时间；回放测试可构造任意事件序列。
6. 整数与浮点边界：包 A 时长 Long 转 Float 显式 `toFloat()`；包 B 上取整用整数除法 `(n + 3) / 4`，无 Int/Float 混算；包 C 印位序号为 Int，印距为 Float 并单独钳制。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（Shelfoven* / Inkbrocade* / Readseal*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 noop / clamped / settled / rejected，包 B 记 invalid / clamped / kept / rejected，包 C 记 marked / clamped / trimmed / rejected；对应支路不设的字段不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：38 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。
- 契约偏差记录：
  - 包 A 事件清单字面只写 `Enter(atMs)`，但判据④需要书数入口，实现为 `Enter(atMs: Long, bookCount: Int)`；若验收口径要求书数另立事件，需回传调度层裁定。
  - 包 C 判据按「章数与批注数」算印位，实现为 `DataReady(chapters: Int, annotatedCount: Int)`，批注章节默认前 N 章；若接线侧批注定位是章节布尔列表，需在接线单改事件载荷。
  - 包 B 判据③下界 1 在 n>0 时不可达（`ceil(n/4) ≥ 1`），下界钳制判定与 `coerceIn` 防御代码已就位。
  - 三包 Failed 分支无事件入口，按契约四态对称预留。

## 7. 交接

- 待壳层接线：`ShelfovenHost` / `InkbrocadeHost` / `ReadsealHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为书架页暖光烘托层、封面织锦底纹、读完一章连印带；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块提示：包 A 目标亮度随书数线性衰减，接线侧画暖光时无需再除书数；包 B 密度即单元数占满幅比例，纹样排布可直接用 `repeatDensity`；包 C 裁剪保留的是最后 40 枚（序号不重排），接线侧取印位时按 `dots.first().index` 对齐即可。

## 8. 回执

域: core/host/{shelfoven,inkbrocade,readseal}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W434 | 新建 12 | 测试 38 条 | 判废 0 | 对照组 0
