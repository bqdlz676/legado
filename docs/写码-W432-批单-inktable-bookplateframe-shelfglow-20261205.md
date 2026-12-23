# 写码报告 W-432 · 批单一单三包（墨案书案 / 藏书票框 / 书架柔光）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{inktable,bookplateframe,shelfglow}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1278：
  - 包 A `core/src/main/java/io/legado/app/core/host/inktable/`：`InktableModel.kt`（73）、`InktableHost.kt`（188）、`InktableStats.kt`（34）；测试 `core/src/test/java/io/legado/app/core/host/inktable/InktableHostTest.kt`（180，14 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/bookplateframe/`：`BookplateframeModel.kt`（72）、`BookplateframeHost.kt`（159）、`BookplateframeStats.kt`（31）；测试 `core/src/test/java/io/legado/app/core/host/bookplateframe/BookplateframeHostTest.kt`（163，15 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/shelfglow/`：`ShelfglowModel.kt`（67）、`ShelfglowHost.kt`（131）、`ShelfglowStats.kt`（29）；测试 `core/src/test/java/io/legado/app/core/host/shelfglow/ShelfglowHostTest.kt`（151，14 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库与 `org.junit`（本单三包未使用 `kotlin.math`）；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / `kotlin.reflect` / 系统时钟调用（三包均不携带时间量，Host 不取系统时钟）。
- 单文件物理行 ≤188（硬顶 600）；每包 `@Test` ≥11，合计 43 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录、`core/text/layout`、`core/bubble`、`core/chronicle`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 墨案书案（inktable）

公开签名：
- `data class TableItem(name: String, x: Float, y: Float)`（InktableModel.kt:16）
- `data class InktableState(items: List<TableItem>, deskWidth: Float)`（InktableModel.kt:28）
- `sealed interface InktableEvent`：`DataReady(items)` / `SetDesk(w)` / `Reset`（InktableModel.kt:34）
- `enum class InktableMark { PLAIN, CLAMPED, DEDUPED, TRIMMED, REMAPPED, REJECTED }`（InktableModel.kt:47）
- `enum class InktableStage { Ready, Degraded, Empty, Failed }`（InktableModel.kt:68）
- `class InktableHost`：`dispatch(event): InktableState`；可读 `state / stage / lastMark / stats`（InktableHost.kt:47、31、35、39）
- `data class InktableStats(eventTotal, rejectedCount, clampedCount, dedupedCount, trimmedCount, remappedCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（InktableStats.kt:11、21、32）

判据编号 ↔ 落点 `文件:行`：
- 判据①（deskWidth 钳到 [320,1600] dp，越界计 clamped）：InktableHost.kt:128 `coerceIn(DESK_MIN, DESK_MAX)`；InktableHost.kt:129 双向越界判定；InktableHost.kt:149 计入 `clampedCount`；区间常量 InktableHost.kt:175-176。
- 判据②（x / y 钳到 [0,1]，越界计 clamped）：InktableHost.kt:76-77 双向越界判定；InktableHost.kt:84-85 `coerceIn(COORD_MIN, COORD_MAX)`；InktableHost.kt:109 计入 `clampedCount`。
- 判据③（同 name 重复保留先到者，计 deduped）：InktableHost.kt:72 `seen.add` 命中即跳过；InktableHost.kt:110 计入 `dedupedCount`。
- 判据④（器物超过 6 件只保留前 6 件，计 trimmed）：InktableHost.kt:91-93 `take(MAX_ITEMS)`；InktableHost.kt:111 计入 `trimmedCount`；容量常量 InktableHost.kt:186。
- 判据⑤（deskWidth 变化时 x 按比例重映射，计 remapped）：InktableHost.kt:132 有器物且宽度变化才重映射；InktableHost.kt:134-136 `x * newWidth / oldWidth` 后再钳回 [0,1]；InktableHost.kt:151 计入 `remappedCount`。
- 判据⑥（四态 Ready / Degraded(有 clamped/deduped/trimmed/remapped) / Empty(无器物) / Failed）：InktableHost.kt:165-170 `refreshStage`（Degraded 优先 → Empty → Ready）；InktableModel.kt:68 `InktableStage`。Failed 分支为契约对称预留，当前事件集合内无触发路径。

### 2.2 包 B · 藏书票框（bookplateframe）

公开签名：
- `data class FrameSpec(widthMm: Float, heightMm: Float, innerPadMm: Float)`（BookplateframeModel.kt:16）
- `data class FrameState(spec: FrameSpec, aspect: Float, valid: Boolean)`（BookplateframeModel.kt:29）
- `sealed interface BookplateframeEvent`：`SetSize(w, h)` / `SetPad(p)` / `Reset`（BookplateframeModel.kt:36）
- `enum class BookplateframeMark { PLAIN, CLAMPED, EXTREME, RECLAMPED, REJECTED }`（BookplateframeModel.kt:49）
- `enum class BookplateframeStage { Ready, Degraded, Empty, Failed }`（BookplateframeModel.kt:67）
- `class BookplateframeHost`：`dispatch(event): FrameState`；可读 `state / stage / lastMark / stats`（BookplateframeHost.kt:47、31、35、39）
- `data class BookplateframeStats(eventTotal, rejectedCount, clampedCount, extremeCount, reclampedCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（BookplateframeStats.kt:10、19、29）

判据编号 ↔ 落点 `文件:行`：
- 判据①（宽高 ≤0 时 valid=false 且 aspect 恒 0，后续 SetPad 被拒计 rejected）：BookplateframeHost.kt:68-71 非法尺寸落零规格、`valid=false`；BookplateframeHost.kt:110-113 画幅未设或非法时改内边距一律驳回、计入 `rejectedCount`。
- 判据②（innerPadMm 钳到 [2, min(宽,高)/4]，越界计 clamped）：BookplateframeHost.kt:119 上限 `(minDim/4).coerceAtLeast(PAD_MIN)`；BookplateframeHost.kt:120 `coerceIn(PAD_MIN, upper)`；BookplateframeHost.kt:121 越界判定；BookplateframeHost.kt:126 计入 `clampedCount`。
- 判据③（aspect = 宽/高，钳到 [0.25, 4]，越界计 clamped）：BookplateframeHost.kt:77 `coerceIn(ASPECT_MIN, ASPECT_MAX)`；BookplateframeHost.kt:78 越界判定；BookplateframeHost.kt:100 计入 `clampedCount`。
- 判据④（长宽比极端 aspect <0.5 或 >2 时 valid=false，计 extreme）：BookplateframeHost.kt:81 软区间判定；BookplateframeHost.kt:82 `valid = !extreme`；BookplateframeHost.kt:101 计入 `extremeCount`。
- 判据⑤（尺寸变化后 innerPad 按新上限重新钳，计 reclamped）：BookplateframeHost.kt:86 新上限；BookplateframeHost.kt:88 既有内边距越出新上限判定；BookplateframeHost.kt:89 重钳落点；BookplateframeHost.kt:102 计入 `reclampedCount`。
- 判据⑥（四态 Ready / Degraded(有 clamped/extreme/reclamped) / Empty(未设尺寸) / Failed）：BookplateframeHost.kt:139-144 `refreshStage`（Degraded 优先 → 非法 Empty → Ready）；BookplateframeModel.kt:67 `BookplateframeStage`。Failed 分支为契约对称预留，当前事件集合内无触发路径。

### 2.3 包 C · 书架柔光（shelfglow）

公开签名：
- `data class GlowSpot(index: Int, radius: Float, intensity: Float)`（ShelfglowModel.kt:16）
- `data class ShelfglowState(spots: List<GlowSpot>, selectedIndex: Int)`（ShelfglowModel.kt:28）
- `sealed interface ShelfglowEvent`：`DataReady(count)` / `Select(index)` / `Reset`（ShelfglowModel.kt:34）
- `enum class ShelfglowMark { PLAIN, CLAMPED, REFLOWED, REJECTED }`（ShelfglowModel.kt:47）
- `enum class ShelfglowStage { Ready, Degraded, Empty, Failed }`（ShelfglowModel.kt:62）
- `class ShelfglowHost`：`dispatch(event): ShelfglowState`；可读 `state / stage / lastMark / stats`（ShelfglowHost.kt:47、31、35、39）
- `data class ShelfglowStats(eventTotal, rejectedCount, clampedCount, reflowedCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ShelfglowStats.kt:10、18、27）

判据编号 ↔ 落点 `文件:行`：
- 判据①（count ≤0 不放光斑，计 rejected）：ShelfglowHost.kt:57-61 清空光斑、`REJECTED`、计入 `rejectedCount`。
- 判据②（radius 恒 1.0，intensity 按到选中态距离衰减）：ShelfglowHost.kt:108 `MAX_INTENSITY / (1 + distance)` 反比衰减；ShelfglowHost.kt:110 `radius = RADIUS`（常量 ShelfglowHost.kt:125）。
- 判据③（intensity 钳到 [0, 0.5]，计 clamped）：ShelfglowHost.kt:109 `coerceIn(INTENSITY_MIN, MAX_INTENSITY)` 防御性钳制；区间常量 ShelfglowHost.kt:128-129。
- 判据④（Select 越界被拒，计 rejected）：ShelfglowHost.kt:75-78 空书架 / 负下标 / 超上限一律驳回、计入 `rejectedCount`。
- 判据⑤（选中索引变化时所有 intensity 重算，计 reflowed）：ShelfglowHost.kt:88 按新选中重建光斑；ShelfglowHost.kt:91-92 `degradedSeen` 置位、计入 `reflowedCount`。
- 判据⑥（四态 Ready / Degraded(有 clamped/reflowed) / Empty(无书) / Failed）：ShelfglowHost.kt:115-120 `refreshStage`（Degraded 优先 → Empty → Ready）；ShelfglowModel.kt:62 `ShelfglowStage`。Failed 分支为契约对称预留，当前事件集合内无触发路径。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'inktable|bookplateframe|shelfglow'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/bookplateframe
core/src/main/java/io/legado/app/core/host/inktable
core/src/main/java/io/legado/app/core/host/shelfglow
core/src/test/java/io/legado/app/core/host/bookplateframe
core/src/test/java/io/legado/app/core/host/inktable
core/src/test/java/io/legado/app/core/host/shelfglow
```
仓内无其他同名目录；`core/host/` 下既有子目录未触碰。

### 3.2 类名层

命令：
```
grep -rnE "(class|data class|enum class|sealed interface|object)\s+(TableItem|InktableState|InktableEvent|InktableMark|InktableStage|InktableHost|InktableStats|FrameSpec|FrameState|BookplateframeEvent|BookplateframeMark|BookplateframeStage|BookplateframeHost|BookplateframeStats|GlowSpot|ShelfglowState|ShelfglowEvent|ShelfglowMark|ShelfglowStage|ShelfglowHost|ShelfglowStats)\b" core/src app/src | grep -vE '/host/(inktable|bookplateframe|shelfglow)/'
```
输出：0 行（exit 1）。本单新声明类型在三包目录之外无同名 class / object / enum / interface。

### 3.3 符号层

命令：
```
grep -rnE "\b(TableItem|InktableState|InktableEvent|InktableMark|InktableStage|InktableHost|InktableStats|FrameSpec|FrameState|BookplateframeEvent|BookplateframeMark|BookplateframeStage|BookplateframeHost|BookplateframeStats|GlowSpot|ShelfglowState|ShelfglowEvent|ShelfglowMark|ShelfglowStage|ShelfglowHost|ShelfglowStats)\b" core/src app/src | grep -vE '/host/(inktable|bookplateframe|shelfglow)/'
```
输出：0 行（exit 1）。本单新符号在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(inktable|bookplateframe|shelfglow)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(inktable|bookplateframe|shelfglow)'
```
输出：0 行（exit 1）。`origin/green` 引用存在（a9e6ef9，17679 个在册文件），本单三包 host 路径在远支中不存在。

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
12 件全部 IN-BAND：Model 有效行 17–29、Host 有效行 87–136、Stats 有效行 17–21、Test 有效行 131–160。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`InktableState` / `FrameState` / `ShelfglowState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：书案器物摆放接包 A，藏书票四角花纹位接包 B，书架背板暗角柔光接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；三包新符号均无仓内重名（§3.2），接线单不需要按全限定名消歧。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无源：包 A 空列表 `DataReady` 落 Empty，`SetDesk` 在空案仍可动作；包 B 未设尺寸时 `SetPad` 一律驳回，不留半初始化画幅；包 C count ≤0 清空光斑落 Empty，空书架 `Select` 驳回。全程不留空白态或崩溃路径。
2. 越界与非法输入：包 A 宽度 / 坐标双向越界钳制、非有限（NaN / Infinite）坐标与宽度拒入；包 B 宽高非有限拒入、长宽比与内边距双向钳制、内边距上限随小边收缩且不低于下界 2；包 C 下标负向与超上限双向外拒、强度防御性钳到 [0,0.5]。所有归一不抛异常。
3. 时序与幂等：包 A 重复同名只认先到、超 6 件稳定取前 6；包 B 重新 `SetSize` 保留既有内边距并按新上限重钳；包 C 重新 `DataReady` 保留仍在范围内的选中位，否则回落首条；`Select` 对同一选中位重复触发幂等，不重复计 reflowed。
4. 快照回退：三包 `Reset` 均回到初始快照；累计统计不清零，避免复位后观测打点丢失。
5. 时钟边界：本单三包状态迁移不依赖任何墙钟；回放测试可构造任意事件序列，Host 内部不读取系统时间。
6. 整数与浮点边界：包 A 宽度比例换算先取 `newWidth / oldWidth`（Float），oldWidth 恒 ≥320 不除零；包 B 长宽比除法仅在 h>0 分支执行；包 C 距离用整数差值后显式 `toFloat()`，无 Int×Long / Int/Float 混算。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（Inktable* / Bookplateframe* / Shelfglow*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 clamped / deduped / trimmed / remapped / rejected，包 B 记 clamped / extreme / reclamped / rejected，包 C 记 clamped / reflowed / rejected；对应支路不设的字段不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：43 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。
- 契约偏差记录：
  - 包 C 的 clamped 支路在当前反比衰减公式（原始值天然落在 (0,0.5]）下不可达，钳制判定与 `coerceIn` 防御代码已就位；
  - 三包 Failed 分支无事件入口，按契约四态对称预留；
  - 包 B 判据①字面只要求「后续 SetPad 计 rejected」，本单对非法 `SetSize` 同样记一次 rejected（拒绝非法画幅输入），若验收口径要求非法尺寸不计 rejected，需回传调度层裁定。

## 7. 交接

- 待壳层接线：`InktableHost` / `BookplateframeHost` / `ShelfglowHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为书案器物摆放、藏书票边框花纹位、书架背板柔光域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块提示：包 A `TableItem.x` 为归一化坐标，宽度重映射只动 x、不动 y；包 B `FrameSpec.innerPadMm` 首次设尺寸落到下界 2mm，后续 `SetPad` 与 `SetSize` 都会按当前画幅上限重钳；包 C `GlowSpot.radius` 全书架统一，接线侧画光斑时无需再算半径。

## 8. 回执

域: core/host/{inktable,bookplateframe,shelfglow}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W432 | 新建 12 | 测试 43 条 | 判废 0 | 对照组 0
