# 写码报告 W-424 · 批单一单三包（墨边 / 页脊缩略 / 章节分隔线）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{inkmargin,pagethumb,chapterrule}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1471：
  - 包 A `core/src/main/java/io/legado/app/core/host/inkmargin/`：`InkMarginModel.kt`（69）、`InkMarginHost.kt`（203）、`InkMarginStats.kt`（35）；测试 `core/src/test/java/io/legado/app/core/host/inkmargin/InkMarginHostTest.kt`（165，14 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/pagethumb/`：`PagethumbModel.kt`（75）、`PagethumbHost.kt`（224）、`PagethumbStats.kt`（37）；测试 `core/src/test/java/io/legado/app/core/host/pagethumb/PagethumbHostTest.kt`（162，15 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/chapterrule/`：`ChapterruleModel.kt`（72）、`ChapterruleHost.kt`（227）、`ChapterruleStats.kt`（38）；测试 `core/src/test/java/io/legado/app/core/host/chapterrule/ChapterruleHostTest.kt`（164，14 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库、`kotlin` 浮点成员（`coerceIn` / `isNaN` / `isInfinite`）与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（三包均不携带时间量，Host 不取系统时钟）。
- 单文件物理行 ≤227（硬顶 600）；每包 `@Test` ≥11，合计 43 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录、`core/text/layout`、`core/bubble`、`core/chronicle`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 墨边动态留白（inkmargin）

公开签名：
- `data class MarginSpec(base: Float, top: Float, bottom: Float)`（InkMarginModel.kt:16）
- `data class InkMarginState(spec: MarginSpec, annotated: Boolean)`（InkMarginModel.kt:28）
- `sealed interface InkMarginEvent`：`SetBase(value)` / `SetAnnotated(flag)` / `Reset`（InkMarginModel.kt:34、36、39）
- `enum class MarginRole { PLAIN, CLAMPED, TOGGLED, REJECTED, IDEMPOTENT }`（InkMarginModel.kt:46）
- `enum class MarginStage { Ready, Degraded, Empty, Failed }`（InkMarginModel.kt:64）
- `class InkMarginHost`：`dispatch(event): InkMarginState`；可读 `state / stage / reason / lastMark / stats`（InkMarginHost.kt:78、54、61、65、70）
- `data class InkMarginStats(eventTotal, rejectedCount, clampedCount, toggledCount, idempotentCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（InkMarginStats.kt:12、22、33）

判据编号 ↔ 落点 `文件:行`：
- 判据①（base 钳到 [8, 48] dp，越界计 clamped）：InkMarginHost.kt:27 `BASE_MIN`、:30 `BASE_MAX`；InkMarginHost.kt:103 `baseClamped` 判定；InkMarginHost.kt:104 `coerceIn(BASE_MIN, BASE_MAX)`；InkMarginHost.kt:109 计入 `clampedCount`。
- 判据②（有批注 top 加宽 12dp、bottom 加宽 8dp；无批注回落 base，切换记 toggled）：InkMarginHost.kt:39 `TOP_ADD`、:42 `BOTTOM_ADD`；InkMarginHost.kt:160-161 `marginsFor` 按 annotated 选择原值；InkMarginHost.kt:131 计入 `toggledCount`；InkMarginHost.kt:127 批注态重算边缘。
- 判据③（top / bottom 最终钳到 [0, 96]）：InkMarginHost.kt:33 `EDGE_MIN`、:36 `EDGE_MAX`；InkMarginHost.kt:162-163 `coerceIn(EDGE_MIN, EDGE_MAX)`；越界并入 `clampedCount`（InkMarginHost.kt:109、139）。
- 判据④（`SetBase` 传入非有限值被拒计 rejected）：InkMarginHost.kt:92 `value.isNaN() || value.isInfinite()` 判定；InkMarginHost.kt:93 `fail(...)` 置 Failed 并计入 `rejectedCount`。
- 判据⑤（连续两次相同 base 不下发新状态，幂等计 idempotent）：InkMarginHost.kt:97-100 同值短路，`idempotentCount+1`、`IDEMPOTENT`，不发新快照。
- 判据⑥（四态 Ready / Degraded(有 clamped/toggled) / Empty(未设 base) / Failed）：InkMarginHost.kt:168-174 `refreshStage`（Failed 优先 → Empty → Degraded → Ready）；InkMarginModel.kt:64 `MarginStage`。

### 2.2 包 B · 页脊缩略条（pagethumb）

公开签名：
- `data class ThumbMark(page: Int, kind: String)`（PagethumbModel.kt:15）
- `data class ThumbState(total: Int, current: Int, marks: List<ThumbMark>)`（PagethumbModel.kt:27）
- `sealed interface PagethumbEvent`：`SetTotal(n)` / `MoveTo(page)` / `DataReady(marks)` / `Reset`（PagethumbModel.kt:34、36、39、42）
- `enum class ThumbRole { PLAIN, DROPPED, INVALID, DEDUPED, CLAMPED, REJECTED }`（PagethumbModel.kt:49）
- `enum class ThumbStage { Ready, Degraded, Empty, Failed }`（PagethumbModel.kt:70）
- `class PagethumbHost`：`dispatch(event): ThumbState`；可读 `state / stage / reason / lastMark / stats`（PagethumbHost.kt:66、52、59、63、67）
- `data class PagethumbStats(eventTotal, rejectedCount, droppedCount, invalidCount, dedupedCount, clampedCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（PagethumbStats.kt:12、23、35）

判据编号 ↔ 落点 `文件:行`：
- 判据①（total < 1 视为无书，`MoveTo` 被拒计 rejected）：PagethumbHost.kt:121 `total < 1`；PagethumbHost.kt:122 `reject()`；PagethumbHost.kt:214-217 `reject()` 计入 `rejectedCount`。
- 判据②（current 钳到 [1, total]，越界计 clamped）：PagethumbHost.kt:124 `clamped` 判定；PagethumbHost.kt:125 `coerceIn(1, total)`；PagethumbHost.kt:128 计入 `clampedCount`；`SetTotal` 收缩时既有 current 同路钳制（PagethumbHost.kt:91、94）。
- 判据③（marks 越界页丢弃计 dropped；kind 非 BOOKMARK/NOTE 回落 BOOKMARK 计 invalid）：PagethumbHost.kt:149-150 越界 `dropped += 1` 跳过；PagethumbHost.kt:153-157 kind 白名单判定，非法 `invalid += 1` 并回落 `KIND_BOOKMARK`。
- 判据④（同页多标记保留先到者计 deduped）：PagethumbHost.kt:160 `seen.contains(mark.page)`；PagethumbHost.kt:161 `deduped += 1` 跳过。
- 判据⑤（marks 按 page 升序稳定排序）：PagethumbHost.kt:168 `kept.sortedBy { it.page }`（Kotlin 排序稳定，同序保留先到者）。
- 判据⑥（四态 Ready / Degraded(有 dropped/invalid/deduped/clamped) / Empty(未设 total) / Failed）：PagethumbHost.kt:203-209 `refreshStage`；PagethumbModel.kt:70 `ThumbStage`。本包事件集合内无独立失败入口，Failed 分支为契约对称预留，当前不可达。

### 2.3 包 C · 章节分隔线（chapterrule）

公开签名：
- `data class ChapterRuleStyle(level: Int, weight: Float, dashed: Boolean)`（ChapterruleModel.kt:16）
- `data class ChapterRuleState(styles: List<ChapterRuleStyle>, activeLevel: Int)`（ChapterruleModel.kt:28）
- `sealed interface ChapterruleEvent`：`DataReady(styles)` / `SetLevel(n)` / `Reset`（ChapterruleModel.kt:34、36、39）
- `enum class RuleRole { PLAIN, CLAMPED, FORCED, DEDUPED, FALLBACK, REJECTED }`（ChapterruleModel.kt:46）
- `enum class RuleStage { Ready, Degraded, Empty, Failed }`（ChapterruleModel.kt:67）
- `class ChapterruleHost`：`dispatch(event): ChapterRuleState`；可读 `state / stage / reason / lastMark / stats / activeStyle`（ChapterruleHost.kt:79、43、50、54、58、71）
- `data class ChapterruleStats(eventTotal, rejectedCount, clampedCount, forcedCount, dedupedCount, fallbackCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ChapterruleStats.kt:13、24、36）

判据编号 ↔ 落点 `文件:行`：
- 判据①（level 钳到 [1, 4]，越界计 clamped）：ChapterruleHost.kt:102 `levelClamped` 判定；ChapterruleHost.kt:103 `coerceIn(LEVEL_MIN, LEVEL_MAX)`（常量 :27、:30）；ChapterruleHost.kt:118 计入 `clampedCount`。
- 判据②（weight 钳到 [0.5, 3.0]，越界计 clamped）：ChapterruleHost.kt:104 `weightClamped` 判定；ChapterruleHost.kt:105 `coerceIn(WEIGHT_MIN, WEIGHT_MAX)`（常量 :33、:36）；与 level 钳制合并累计 `clampedCount`。
- 判据③（level ≥3 时 dashed 强制 true 计 forced）：ChapterruleHost.kt:106 `forceDash = level >= FORCED_LEVEL`（常量 :39）；ChapterruleHost.kt:107 `dashed = raw.dashed || forceDash`；ChapterruleHost.kt:115 计入 `forcedCount`。
- 判据④（无匹配 level 回落 level=1 计 fallback；连 level=1 也无则 activeStyle 为 null）：ChapterruleHost.kt:71-76 `activeStyle` 先精确匹配再回落 level=1；ChapterruleHost.kt:191-197 `applyFallback()`；ChapterruleHost.kt:135-137、167-169 计入 `fallbackCount`。
- 判据⑤（同 level 重复保留先到者计 deduped）：ChapterruleHost.kt:109 `seen.contains(level)`；ChapterruleHost.kt:110 `deduped += 1` 跳过。
- 判据⑥（四态 Ready / Degraded(有 clamped/forced/deduped/fallback) / Empty(无样式) / Failed）：ChapterruleHost.kt:199-205 `refreshStage`；ChapterruleModel.kt:67 `RuleStage`。非有限线宽进 Failed，见 ChapterruleHost.kt:98-100。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'inkmargin|pagethumb|chapterrule'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/chapterrule
core/src/main/java/io/legado/app/core/host/inkmargin
core/src/main/java/io/legado/app/core/host/pagethumb
core/src/test/java/io/legado/app/core/host/chapterrule
core/src/test/java/io/legado/app/core/host/inkmargin
core/src/test/java/io/legado/app/core/host/pagethumb
```
仓内无其他同名目录；`core/host/` 下既有子目录未触碰。

### 3.2 类名层

命令：
```
grep -rnE "(class|data class|enum class|sealed interface|object)\s+(MarginSpec|InkMarginState|InkMarginEvent|MarginRole|MarginStage|InkMarginHost|InkMarginStats|ThumbMark|ThumbState|PagethumbEvent|ThumbRole|ThumbStage|PagethumbHost|PagethumbStats|ChapterRuleStyle|ChapterRuleState|ChapterruleEvent|RuleRole|RuleStage|ChapterruleHost|ChapterruleStats)\b" core/src app/src | grep -vE '/host/(inkmargin|pagethumb|chapterrule)/'
```
输出：0 行（exit 1）。三包新声明类型在目录之外无同名 class/object/enum/interface。

### 3.3 符号层

命令：
```
grep -rnE "\b(MarginSpec|InkMarginState|InkMarginEvent|MarginRole|MarginStage|InkMarginHost|InkMarginStats|ThumbMark|ThumbState|PagethumbEvent|ThumbRole|ThumbStage|PagethumbHost|PagethumbStats|ChapterRuleStyle|ChapterRuleState|ChapterruleEvent|RuleRole|RuleStage|ChapterruleHost|ChapterruleStats)\b" core/src app/src | grep -vE '/host/(inkmargin|pagethumb|chapterrule)/'
```
输出：0 行（exit 1）。本包新符号在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(inkmargin|pagethumb|chapterrule)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(inkmargin|pagethumb|chapterrule)'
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
补充：以本单三包 main 目录为根、`--globs "*.kt"` 复扫，扫描声明 18 个、孤儿 18 个——18 个新公开符号暂无生产调用方，属新层未接线预期，待壳层接线单收口（见 §7）。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 28–30、Host 有效行 144–174、Stats 有效行 21–23、Test 有效行 141–146。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`InkMarginState` / `ThumbState` / `ChapterRuleState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：阅读页版心留白调度接包 A，双击页边浮出的页脊缩略条接包 B，卷首 / 章节装饰横线接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Role / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；三包新符号均无仓内重名，接线单不需要按全限定名消歧。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无源：包 A 未设 base 时落 Empty，`SetAnnotated` 在默认兜底位上仍可动作、不抛异常；包 B 无书时落 Empty，`DataReady` 全部标记丢弃、`MoveTo` 一律驳回；包 C 无样式时落 Empty，`SetLevel` 被拒。全程不留空白态。
2. 越界与非法输入：包 A base 双向越界钳制、非有限浮点进 Failed；包 B 页码越界钳制、标记页越界丢弃、非法 kind 回落书签；包 C level / weight 双向越界钳制、非有限线宽进 Failed。所有归一不抛异常。
3. 时序与幂等：包 A 重复相同 base 幂等不下发新快照；批注态重复设置不重复计 toggled；包 B 重新 `DataReady` 清掉上一帧陈旧标记；`SetTotal` 收缩会过滤掉超出新边界的既有标记；包 C 重新 `DataReady` 整体替换样式序列；`SetLevel` 先于载入选择的层级在载入后按归一表重判回落。
4. 快照回退：三包 `Reset` 均回到初始快照；累计统计不清零，避免复位后观测打点丢失。
5. 时钟边界：本单三包状态迁移不依赖任何墙钟；回放测试可构造任意事件序列，Host 内部不读取系统时间。
6. 浮点边界：包 A base、包 C weight 入参为 NaN / Infinite 时进 Failed 并携带原因；包 B 维度为 Int 无浮点支路。钳制结果一律 `coerceIn` 收口，快照内不出现 NaN。
7. 兜底缺口：包 C 当前层级既无精确匹配、又无 level=1 样式时，`activeStyle` 为 null，接线侧绘制前需判空，不回退到默认臆造线型。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Role`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（Margin* / Thumb* / Rule*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 clamped / toggled / idempotent / rejected，包 B 记 dropped / invalid / deduped / clamped / rejected，包 C 记 clamped / forced / deduped / fallback / rejected；包 A 无丢弃支路、包 B 无幂等支路，对应字段不设，不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线；`reason` 是 Failed 携带的只读说明，不属于事件集合；包 C 的 `activeStyle` 是派生只读视图，不参与事件迁移。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：43 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。
- 契约偏差记录：包 A 判据③ top / bottom 钳制支路在当前 base 域 [8,48] 与批注加宽（+12 / +8）下天然落在 [8,60]，不触及 [0,96] 边界，钳制判定与 `coerceIn` 防御代码已就位；包 B Failed 分支无事件入口可触发，为契约对称预留；包 C 判据④在无 level=1 时 `activeStyle` 为 null，Stage 仍按「无样式」与降级口径判定，未另设第五态。若验收口径要求上述支路必须由事件直接打穿，需回传调度层裁定。

## 7. 交接

- 待壳层接线：`InkMarginHost` / `PagethumbHost` / `ChapterruleHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为版心留白调度、页脊缩略条、章节分隔线装饰域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块提示：包 B `ThumbMark.kind` 取值域为 `BOOKMARK` / `NOTE`，接线侧画缩略条时按 kind 选墨色；包 C `ChapterRuleStyle.dashed` 在 level≥3 已被 Host 强制，接线侧无需再判层级；包 A `InkMarginState.annotated` 是批注态快照，接线侧不应反过来用它推断批注列表。

## 8. 回执

域: core/host/{inkmargin,pagethumb,chapterrule}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W424 | 新建 12 | 测试 43 条 | 判废 0 | 对照组 0
