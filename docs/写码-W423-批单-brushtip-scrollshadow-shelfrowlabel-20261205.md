# 写码报告 W-423 · 批单一单三包（笔锋 / 滚动投影 / 书架行标）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{brushtip,scrollshadow,shelfrowlabel}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1368：
  - 包 A `core/src/main/java/io/legado/app/core/host/brushtip/`：`BrushtipModel.kt`（67）、`BrushtipHost.kt`（173）、`BrushtipStats.kt`（31）；测试 `core/src/test/java/io/legado/app/core/host/brushtip/BrushtipHostTest.kt`（187，16 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/scrollshadow/`：`ScrollShadowModel.kt`（66）、`ScrollShadowHost.kt`（154）、`ScrollShadowStats.kt`（29）；测试 `core/src/test/java/io/legado/app/core/host/scrollshadow/ScrollShadowHostTest.kt`（164，14 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/shelfrowlabel/`：`ShelfRowLabelModel.kt`（69）、`ShelfRowLabelHost.kt`（186）、`ShelfRowLabelStats.kt`（36）；测试 `core/src/test/java/io/legado/app/core/host/shelfrowlabel/ShelfRowLabelHostTest.kt`（206，16 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库、`kotlin.math`（`min`）与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（三包均不携带时间量，Host 不取系统时钟）。
- 单文件物理行 ≤206（硬顶 600）；每包 `@Test` ≥11，合计 46 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录、`core/text/layout`、`core/bubble`、`core/chronicle`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 笔锋宽度曲线（brushtip）

公开签名：
- `data class StrokeSample(speed: Float, pressure: Float)`（BrushtipModel.kt:13）
- `data class BrushtipState(samples: List<StrokeSample>, width: Float, taper: Float)`（BrushtipModel.kt:22）
- `sealed interface BrushtipEvent`：`Begin` / `Feed(speed, pressure)` / `End` / `Reset`（BrushtipModel.kt:31、33、36、39、42）
- `enum class BrushtipMark { PLAIN, REJECTED, CLAMPED, TRIMMED, TAPERED }`（BrushtipModel.kt:50）
- `enum class BrushtipStage { Ready, Degraded, Empty, Failed }`（BrushtipModel.kt:62）
- `class BrushtipHost`：`dispatch(event): BrushtipState`；可读 `state / stage / lastMark / stats`（BrushtipHost.kt:27、31、35、39）
- `data class BrushtipStats(eventTotal, rejectedCount, clampedCount, trimmedCount, taperedCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（BrushtipStats.kt:10、19、29）

判据编号 ↔ 落点 `文件:行`：
- 判据①（speed / pressure 非有限值（isNaN 或 isInfinite）样本丢弃计 rejected）：BrushtipHost.kt:69-70 有限性判定（`!x.isNaN() && !x.isInfinite()`，不调用不存在的 `kotlin.math.isFinite`）；BrushtipHost.kt:71-75 丢弃样本、`rejectedCount+1`、`REJECTED`。
- 判据②（speed 钳 [0,3]、pressure 钳 [0,1]，越界计 clamped）：BrushtipHost.kt:80-81 双侧 `coerceIn`；BrushtipHost.kt:82 越界判定；BrushtipHost.kt:112 计入 `clampedCount`。
- 判据③（width = 4.0 × (1 − speed 归一化×0.6) × (0.4 + pressure×0.6)，钳 [1.0, 8.0]）：BrushtipHost.kt:100 速度归一化；BrushtipHost.kt:101-102 基线公式；BrushtipHost.kt:103 宽度钳制。
- 判据④（taper 只由 End 触发，取末样本 pressure 倒数，pressure 为 0 时取 1.0，计 tapered）：BrushtipHost.kt:121 取末样本；BrushtipHost.kt:122-126 倒数兜底；BrushtipHost.kt:127-129 写入 taper、`taperedCount+1`、`TAPERED`。
- 判据⑤（样本超 120 条丢最旧，计 trimmed）：BrushtipHost.kt:90 容量判定；BrushtipHost.kt:91-92 移除最旧并置 `trimmed`；BrushtipHost.kt:113 计入 `trimmedCount`。
- 判据⑥（四态 Ready / Degraded(有 rejected/clamped/trimmed) / Empty(未落笔) / Failed）：BrushtipHost.kt:143-147 `refreshStage`（Degraded 优先 → Empty → Ready）；BrushtipModel.kt:62 `BrushtipStage`。本包事件集合内无独立失败入口，Failed 为契约对称预留，当前不可达。

### 2.2 包 B · 阅读页滚动投影（scrollshadow）

公开签名：
- `data class ShadowEdge(top: Float, bottom: Float)`（ScrollShadowModel.kt:13）
- `data class ScrollState(offset: Float, maxOffset: Float, edge: ShadowEdge)`（ScrollShadowModel.kt:22）
- `sealed interface ScrollShadowEvent`：`SetMax(max)` / `ScrollTo(offset)` / `Nudge(delta)` / `Reset`（ScrollShadowModel.kt:31、33、36、39、42）
- `enum class ShadowMark { PLAIN, REJECTED, CLAMPED, REMAPPED }`（ScrollShadowModel.kt:50）
- `enum class ShadowStage { Ready, Degraded, Empty, Failed }`（ScrollShadowModel.kt:61）
- `class ScrollShadowHost`：`dispatch(event): ScrollState`；可读 `state / stage / lastMark / stats`（ScrollShadowHost.kt:27、31、35、39）
- `data class ScrollShadowStats(eventTotal, rejectedCount, clampedCount, remappedCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ScrollShadowStats.kt:10、18、27）

判据编号 ↔ 落点 `文件:行`：
- 判据①（maxOffset ≤ 0 时所有强度恒 0，且 ScrollTo 计 rejected）：ScrollShadowHost.kt:84-87 ScrollTo 在未设 max 时驳回、`rejectedCount+1`、`REJECTED`；ScrollShadowHost.kt:99-102 Nudge 同口径驳回（边界兜底）；ScrollShadowHost.kt:133-135 `edgeFor` 在 max ≤ 0 时双边强度归 0。
- 判据②（offset 钳到 [0, maxOffset]，越界计 clamped）：ScrollShadowHost.kt:90 偏移 `coerceIn`；ScrollShadowHost.kt:91 越界判定；ScrollShadowHost.kt:125 计入 `clampedCount`。
- 判据③（top = min(1, offset/120)，bottom = min(1, (maxOffset−offset)/120)，均在 [0,1]）：ScrollShadowHost.kt:136 顶部强度；ScrollShadowHost.kt:137 底部强度；跨度常量 `SHADOW_SPAN` 见 ScrollShadowHost.kt:151。
- 判据④（Nudge 后越界计 clamped 且不越出区间）：ScrollShadowHost.kt:106 累加后 `coerceIn`；ScrollShadowHost.kt:108 越界判定；结果写入前经同一钳制收口。
- 判据⑤（maxOffset 变化时 offset 按比例重映射，计 remapped）：ScrollShadowHost.kt:63-67 双正值间按旧上限比例折算；ScrollShadowHost.kt:77 计入 `remappedCount`、置 `REMAPPED`。
- 判据⑥（四态 Ready / Degraded(有 clamped/remapped) / Empty(未设 max) / Failed）：ScrollShadowHost.kt:143-146 `refreshStage`（Empty 优先 → Degraded → Ready）；ScrollShadowModel.kt:61 `ShadowStage`。Failed 为契约对称预留，当前不可达。

### 2.3 包 C · 书架行标可见性与折叠（shelfrowlabel）

公开签名：
- `data class RowLabel(row: Int, text: String, collapsed: Boolean)`（ShelfRowLabelModel.kt:13）
- `data class RowLabelState(labels: List<RowLabel>, visibleRows: Int)`（ShelfRowLabelModel.kt:22）
- `sealed interface ShelfRowLabelEvent`：`DataReady(list)` / `Toggle(row)` / `SetVisibleRows(n)` / `Reset`（ShelfRowLabelModel.kt:30、32、35、38、41）
- `enum class LabelMark { PLAIN, DROPPED, DEDUPED, FILLED, FORCED_OPEN, CLAMPED, REJECTED }`（ShelfRowLabelModel.kt:50）
- `enum class LabelStage { Ready, Degraded, Empty, Failed }`（ShelfRowLabelModel.kt:64）
- `class ShelfRowLabelHost`：`dispatch(event): RowLabelState`；可读 `state / stage / lastMark / stats`（ShelfRowLabelHost.kt:27、31、35、39）
- `data class ShelfRowLabelStats(eventTotal, droppedCount, dedupedCount, filledCount, forcedOpenCount, clampedCount, rejectedCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ShelfRowLabelStats.kt:11、22、34）

判据编号 ↔ 落点 `文件:行`：
- 判据①（labels 按 row 升序稳定排序，row < 0 丢弃计 dropped）：ShelfRowLabelHost.kt:67-69 负行号丢弃；ShelfRowLabelHost.kt:93 `sortBy { it.row }` 稳定升序；ShelfRowLabelHost.kt:106 计入 `droppedCount`。
- 判据②（同 row 重复保留先到者，计 deduped）：ShelfRowLabelHost.kt:72-75 命中 `seen` 即跳过；ShelfRowLabelHost.kt:107 计入 `dedupedCount`。
- 判据③（text 空白用「其他」兜底，计 filled）：ShelfRowLabelHost.kt:77-81 `isBlank()` 判定并替换兜底文案；ShelfRowLabelHost.kt:108 计入 `filledCount`。
- 判据④（第 0 行恒为展开，不允许折叠首行，计 forcedOpen）：ShelfRowLabelHost.kt:85-89 载入即强制展开；ShelfRowLabelHost.kt:128-130 Toggle 首行时再次驳回折叠意图；ShelfRowLabelHost.kt:109 / 130 计入 `forcedOpenCount`。
- 判据⑤（Toggle 到不存在 row 被拒，计 rejected）：ShelfRowLabelHost.kt:116 定位行号；ShelfRowLabelHost.kt:118-121 未命中驳回、`rejectedCount+1`、`REJECTED`。
- 判据⑥（visibleRows 钳到 [1, 200]，计 clamped）：ShelfRowLabelHost.kt:147 行数 `coerceIn`；ShelfRowLabelHost.kt:148 越界判定；ShelfRowLabelHost.kt:151 计入 `clampedCount`。
- 判据⑦（四态 Ready / Degraded(有 dropped/deduped/filled/forcedOpen/clamped) / Empty(无标签) / Failed）：ShelfRowLabelHost.kt:167-171 `refreshStage`（Empty 优先 → Degraded → Ready）；ShelfRowLabelModel.kt:64 `LabelStage`。Failed 为契约对称预留，当前不可达。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'brushtip|scrollshadow|shelfrowlabel'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/brushtip
core/src/main/java/io/legado/app/core/host/scrollshadow
core/src/main/java/io/legado/app/core/host/shelfrowlabel
core/src/test/java/io/legado/app/core/host/brushtip
core/src/test/java/io/legado/app/core/host/scrollshadow
core/src/test/java/io/legado/app/core/host/shelfrowlabel
```
仓内无其他同名目录；`core/host/` 下既有子目录未触碰。

### 3.2 类名层

命令：
```
grep -rnE '(class|data class|enum class|sealed interface|object)\s+(StrokeSample|BrushtipState|BrushtipEvent|BrushtipMark|BrushtipStage|BrushtipHost|BrushtipStats|ShadowEdge|ScrollState|ScrollShadowEvent|ShadowMark|ShadowStage|ScrollShadowHost|ScrollShadowStats|RowLabel|RowLabelState|ShelfRowLabelEvent|LabelMark|LabelStage|ShelfRowLabelHost|ShelfRowLabelStats)\b' core/src app/src | grep -vE '/host/(brushtip|scrollshadow|shelfrowlabel)/'
```
输出：0 行（exit 1）。三包新声明类型在目录之外无同名 class/object/enum/interface。

### 3.3 符号层

命令：
```
grep -rnE '\b(StrokeSample|BrushtipState|BrushtipEvent|BrushtipMark|BrushtipStage|BrushtipHost|BrushtipStats|ShadowEdge|ScrollState|ScrollShadowEvent|ShadowMark|ShadowStage|ScrollShadowHost|ScrollShadowStats|RowLabel|RowLabelState|ShelfRowLabelEvent|LabelMark|LabelStage|ShelfRowLabelHost|ShelfRowLabelStats)\b' core/src app/src | grep -vE '/host/(brushtip|scrollshadow|shelfrowlabel)/'
```
输出：0 行本包新符号引用；唯一同名命中是既有 `androidx.compose.foundation.ScrollState`（`app/src/main/java/io/legado/app/ui/book/read/ink/InkContentEditEditor.kt`），属 Compose 滚动状态类型，与本包 `core.host.scrollshadow.ScrollState` 包名、用途均不同，无 import 交叉链接，不构成冲突。本包新符号在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(brushtip|scrollshadow|shelfrowlabel)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(brushtip|scrollshadow|shelfrowlabel)'
```
输出：0 行（exit 1）。本单三包 host 路径在远支中不存在。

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
补充：以本单三包 main 目录为根、`--globs "*.kt"` 复扫，扫描声明 18 个、孤儿 17 个——17 个新公开符号暂无生产调用方，属新层未接线预期，待壳层接线单收口（见 §7）。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 28–31、Host 有效行 108–137、Stats 有效行 17–23、Test 有效行 144–184。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`BrushtipState` / `ScrollState` / `RowLabelState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：笔锋宽度曲线接手写笔触渲染，滚动投影接阅读页翻页 / 长文滚动边界阴影，书架行标接书架网格左侧分组标签；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；三包新符号均无仓内重名（仅 `ScrollState` 与既有 Compose 类型同名不同包），接线单不需要按全限定名消歧。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无源：包 A 未落笔落 Empty，`End` 在无样本时 taper 兜底 1.0，不除零；包 B 未设 max 时双边强度恒 0，滚动事件一律驳回；包 C 无标签落 Empty，`Toggle` 对任何行号一律驳回，`SetVisibleRows` 仍可独立钳制。全程不留空白态。
2. 越界与非法输入：包 A 速度 / 压感双向越界钳制，NaN / Infinite 样本整条丢弃；包 B 偏移双向越界钳制，负上限按 0 处理；包 C 负行号丢弃、同行去重、空白名兜底、可见行数双向钳制。所有归一不抛异常，快照内不出现 NaN。
3. 时序与幂等：包 A `Begin` 另起一条笔道并清既有采样；同一边界重复触发只累计计数、不改快照；包 B 上限在两个正值间变化时偏移按比例折算，旧上限为 0 时不做除法、偏移保持 0；包 C 重新 `DataReady` 整份替换上一批标签；`Toggle` 对同一行交替折叠 / 展开，幂等可逆。
4. 快照回退：三包 `Reset` 均回到初始快照；累计统计不清零，避免复位后观测打点丢失。
5. 时钟边界：本单三包状态迁移不依赖任何墙钟；回放测试可构造任意事件序列，Host 内部不读取系统时间。
6. 浮点边界：三包入参支路中，包 A 对非有限采样整条拒绝；包 B 强度计算结果由 `min(1f, …)` 收口在 [0,1]；包 C 维度为 Int 无浮点支路。宽度 / 阴影 / 行数出口一律 `coerceIn` 收口。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（Brushtip* / Shadow* / Label*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 rejected / clamped / trimmed / tapered，包 B 记 rejected / clamped / remapped，包 C 记 dropped / deduped / filled / forcedOpen / clamped / rejected；包 A 无行标支路、包 B 无采样容量支路，对应字段不设，不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线；本包未设独立 `reason` 字段，Failed 分支为契约对称预留、当前不可达。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：46 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。
- 契约偏差记录：包 B 判据⑤按比例重映射仅在旧上限与新上限均为正值时触发；旧上限为 0（未布局）直接给新上限时偏移保持 0，不做除零折算。包 B 判据①字面仅约束 `ScrollTo`，实现对未设 max 时的 `Nudge` 同口径驳回，属边界兜底；若验收口径要求 Nudge 在未设 max 时计入别的标记，需回传调度层裁定。包 A `Begin` 语义定为「另起一笔、清既有采样」，若接线侧要求 Begin 保留上一笔缓冲，需回传裁定。

## 7. 交接

- 待壳层接线：`BrushtipHost` / `ScrollShadowHost` / `ShelfRowLabelHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为手写笔触笔锋、阅读页滚动边界阴影、书架网格行标域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块提示：包 A `samples` 为定长 120 容量环形缓冲的等价物，接线侧取末样本算收笔即可；包 B `ShadowEdge.top / bottom` 均为 [0,1] 强度，接线侧乘到既有阴影 alpha 上；包 C `RowLabel.text` 经空白兜底后恒非空，`collapsed` 仅对非首行有意义。

## 8. 回执

域: core/host/{brushtip,scrollshadow,shelfrowlabel}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W423 | 新建 12 | 测试 46 条 | 判废 0 | 对照组 0
