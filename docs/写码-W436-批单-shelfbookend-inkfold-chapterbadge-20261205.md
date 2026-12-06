# 写码报告 W-436 · 批单一单三包（书挡 / 墨褶 / 章节徽标）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{shelfbookend,inkfold,chapterbadge}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`；未 import 已有同名邻近包 `bookendshade`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1440：
  - 包 A `core/src/main/java/io/legado/app/core/host/shelfbookend/`：`ShelfbookendModel.kt`（66）、`ShelfbookendHost.kt`（199）、`ShelfbookendStats.kt`（38）；测试 `core/src/test/java/io/legado/app/core/host/shelfbookend/ShelfbookendHostTest.kt`（168，16 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/inkfold/`：`InkfoldModel.kt`（69）、`InkfoldHost.kt`（204）、`InkfoldStats.kt`（38）；测试 `core/src/test/java/io/legado/app/core/host/inkfold/InkfoldHostTest.kt`（160，16 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/chapterbadge/`：`ChapterbadgeModel.kt`（71）、`ChapterbadgeHost.kt`（193）、`ChapterbadgeStats.kt`（40）；测试 `core/src/test/java/io/legado/app/core/host/chapterbadge/ChapterbadgeHostTest.kt`（194，15 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库与 `org.junit`（本单三包未使用 `kotlin.math`）；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / `kotlin.reflect` / 系统时钟调用（三包均不携带时间量，Host 不取系统时钟）。
- 单文件物理行 ≤204（硬顶 600）；每包 `@Test` ≥11，合计 47 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录、`core/text/layout`、`core/bubble`、`core/chronicle`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 书挡（shelfbookend）

公开签名：
- `data class BookendSpec(afterBook: Int, tilt: Float)`（ShelfbookendModel.kt:14）
- `data class BookendState(specs: List<BookendSpec>, totalThickness: Float)`（ShelfbookendModel.kt:25）
- `sealed interface ShelfbookendEvent`：`DataReady(thicknessList)` / `Reset`（ShelfbookendModel.kt:31、34）
- `enum class ShelfbookendMark { PLAIN, CLAMPED, PLACED, TRIMMED, INVALID, REJECTED }`（ShelfbookendModel.kt:41）
- `enum class ShelfbookendStage { Ready, Degraded, Empty, Failed }`（ShelfbookendModel.kt:61）
- `class ShelfbookendHost`：`dispatch(event): BookendState`；可读 `state / stage / reason / lastMark / stats`（ShelfbookendHost.kt:45、49、53、57、61）
- `data class ShelfbookendStats(eventTotal, rejectedCount, clampedCount, placedCount, trimmedCount, invalidCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ShelfbookendStats.kt:13、24、36）

判据编号 ↔ 落点 `文件:行`：
- 判据①（thicknessList 为空不放书挡，计 rejected）：ShelfbookendHost.kt:96-102 空序列清空快照、置 `REJECTED`、计入 `rejectedCount`；Empty 判定 ShelfbookendHost.kt:176。
- 判据②（书厚钳到 [3, 60] mm，越界计 clamped）：ShelfbookendHost.kt:110 `coerceIn(THICK_MIN, THICK_MAX)`；ShelfbookendHost.kt:111-113 双向越界判定；ShelfbookendHost.kt:140 计入 `clampedCount`；区间常量 ShelfbookendHost.kt:26、29。
- 判据③（累计厚度超过 300mm 时落一个书挡，计 placed）：ShelfbookendHost.kt:117 `acc > MAX_TOTAL` 触发；ShelfbookendHost.kt:118-120 构造落点与倾角；ShelfbookendHost.kt:143 计入 `placedCount`；段累计落挡后从本书重新起算（ShelfbookendHost.kt:121）。
- 判据④（tilt = 0.02 × (1 − position/300)，钳到 [0, 0.02]）：ShelfbookendHost.kt:118 公式，`positionBefore` 为落挡前一段累计厚度（ShelfbookendHost.kt:115）；ShelfbookendHost.kt:119 `coerceIn(TILT_MIN, TILT_MAX)`；倾角常量 ShelfbookendHost.kt:35、38。
- 判据⑤（书挡最多 4 个，超出只保留末端 4 个，计 trimmed）：ShelfbookendHost.kt:125-127 裁减数；ShelfbookendHost.kt:130-131 `takeLast(MAX_BOOKENDS)`；ShelfbookendHost.kt:147 计入 `trimmedCount`；容量常量 ShelfbookendHost.kt:41。
- 判据⑥（四态 Ready / Degraded(有 clamped/trimmed) / Empty(无书) / Failed）：ShelfbookendHost.kt:174-179 `refreshStage`（Empty 优先 → Degraded → Ready）；ShelfbookendModel.kt:61 `ShelfbookendStage`。非有限浮点输入落 Failed（ShelfbookendHost.kt:91-95、188-193）；Failed 分支其余路径按契约四态对称预留。

### 2.2 包 B · 墨褶（inkfold）

公开签名：
- `data class Fold(foldIndex: Int, distanceMm: Float)`（InkfoldModel.kt:14）
- `data class InkfoldState(folds: List<Fold>, inkDepth: Float)`（InkfoldModel.kt:25）
- `sealed interface InkfoldEvent`：`DataReady(folds)` / `SetInkDepth(v)` / `Reset`（InkfoldModel.kt:31、34、37）
- `enum class InkfoldMark { PLAIN, DEDUPED, CLAMPED, EMPTY, INVALID, REJECTED }`（InkfoldModel.kt:44）
- `enum class InkfoldStage { Ready, Degraded, Empty, Failed }`（InkfoldModel.kt:64）
- `class InkfoldHost`：`dispatch(event): InkfoldState`；可读 `state / stage / reason / lastMark / stats`（InkfoldHost.kt:39、43、47、51、55）
- `data class InkfoldStats(eventTotal, rejectedCount, dedupedCount, clampedCount, emptyCount, invalidCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（InkfoldStats.kt:13、24、36）

判据编号 ↔ 落点 `文件:行`：
- 判据①（foldIndex 重复保留先到者，计 deduped）：InkfoldHost.kt:98-103 `LinkedHashMap` 命中即跳过、不计入新值；InkfoldHost.kt:128 计入 `dedupedCount`。
- 判据②（distanceMm 钳到 [0, 60] mm，计 clamped）：InkfoldHost.kt:93 `coerceIn(DIST_MIN, DIST_MAX)`；InkfoldHost.kt:92 双向越界判定；InkfoldHost.kt:132 计入 `clampedCount`；区间常量 InkfoldHost.kt:26、29。
- 判据③（单道暗度 = 0.6 × (1 − distanceMm/60)，整体取均值钳到 [0, 0.6]）：InkfoldHost.kt:116-118 逐道暗度求和；InkfoldHost.kt:119 求均值；InkfoldHost.kt:121 `coerceIn(DEPTH_MIN, DEPTH_MAX)`；暗度满值常量 InkfoldHost.kt:32。
- 判据④（folds 为空时 inkDepth 恒 0，计 empty）：InkfoldHost.kt:107-113 空序列置零、计入 `emptyCount`、`EMPTY` 标记；Empty 判定 InkfoldHost.kt:181。
- 判据⑤（SetInkDepth 越界钳到 [0, 0.6]，计 clamped）：InkfoldHost.kt:152 双向越界判定；InkfoldHost.kt:153 `coerceIn(DEPTH_MIN, DEPTH_MAX)`；InkfoldHost.kt:156 计入 `clampedCount`。
- 判据⑥（四态 Ready / Degraded(有 deduped/clamped) / Empty(无折痕) / Failed）：InkfoldHost.kt:180-184 `refreshStage`（Empty 优先 → Degraded → Ready）；InkfoldModel.kt:64 `InkfoldStage`。非有限浮点输入落 Failed（InkfoldHost.kt:82-85、193-197）；Failed 其余路径按契约对称预留。

### 2.3 包 C · 章节徽标（chapterbadge）

公开签名：
- `data class BadgeStateBadge(index: Int, status: String, annotated: Boolean)`（ChapterbadgeModel.kt:15）
- `data class ChapterbadgeState(badges: List<BadgeStateBadge>, summary: String)`（ChapterbadgeModel.kt:27）
- `sealed interface ChapterbadgeEvent`：`DataReady(chapters)` / `Reset`（ChapterbadgeModel.kt:33、36）
- `enum class ChapterbadgeMark { PLAIN, INVALID, ANNOTATED, TIE, DROPPED, TRIMMED, REJECTED }`（ChapterbadgeModel.kt:43）
- `enum class ChapterbadgeStage { Ready, Degraded, Empty, Failed }`（ChapterbadgeModel.kt:66）
- `class ChapterbadgeHost`：`dispatch(event): ChapterbadgeState`；可读 `state / stage / reason / lastMark / stats`（ChapterbadgeHost.kt:36、40、44、48、52）
- `data class ChapterbadgeStats(eventTotal, rejectedCount, invalidCount, annotatedCount, tieCount, droppedCount, trimmedCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ChapterbadgeStats.kt:13、25、38）

判据编号 ↔ 落点 `文件:行`：
- 判据①（status 只认 "已读"/"在读"/"未读"，其他回落 "未读"，计 invalid）：ChapterbadgeHost.kt:102-107 白名单判定与回落；ChapterbadgeHost.kt:131 计入 `invalidCount`；白名单常量 ChapterbadgeHost.kt:30。
- 判据②（annotated=true 优先显示 "批注" 徽记，计 annotated）：ChapterbadgeHost.kt:108-110 批注计数并保留标记；ChapterbadgeHost.kt:135 计入 `annotatedCount`。
- 判据③（summary 取票数最多档位，平票按 "在读" > "已读" > "未读"，计 tie）：ChapterbadgeHost.kt:123 分档计数；ChapterbadgeHost.kt:124-126 最高票与平票判定；ChapterbadgeHost.kt:127 按 `TIE_ORDER` 取胜出档位；ChapterbadgeHost.kt:139 计入 `tieCount`；次序常量 ChapterbadgeHost.kt:32。
- 判据④（index <0 丢弃，计 dropped）：ChapterbadgeHost.kt:98-100 负下标剔除；ChapterbadgeHost.kt:117 / 143 计入 `droppedCount`。
- 判据⑤（badges 超过 300 条只保留前 300 条，计 trimmed）：ChapterbadgeHost.kt:86-90 裁减数；ChapterbadgeHost.kt:91 `take(MAX_BADGES)`；ChapterbadgeHost.kt:147 计入 `trimmedCount`；容量常量 ChapterbadgeHost.kt:27。
- 判据⑥（四态 Ready / Degraded(有 invalid/annotated/tie/dropped/trimmed) / Empty(无章节) / Failed）：ChapterbadgeHost.kt:176-179 `refreshStage`（Empty 优先 → Degraded → Ready）；ChapterbadgeModel.kt:66 `ChapterbadgeStage`。Failed 分支无事件入口，按契约四态对称预留。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'shelfbookend|inkfold|chapterbadge'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/chapterbadge
core/src/main/java/io/legado/app/core/host/inkfold
core/src/main/java/io/legado/app/core/host/shelfbookend
core/src/test/java/io/legado/app/core/host/chapterbadge
core/src/test/java/io/legado/app/core/host/inkfold
core/src/test/java/io/legado/app/core/host/shelfbookend
```
仓内无其他同名目录；`core/host/` 下既有子目录未触碰。

### 3.2 类名层

命令：
```
grep -rnE "(class|data class|enum class|sealed interface|object)\s+(BookendSpec|BookendState|ShelfbookendEvent|ShelfbookendMark|ShelfbookendStage|ShelfbookendHost|ShelfbookendStats|Fold|InkfoldState|InkfoldEvent|InkfoldMark|InkfoldStage|InkfoldHost|InkfoldStats|BadgeStateBadge|ChapterbadgeState|ChapterbadgeEvent|ChapterbadgeMark|ChapterbadgeStage|ChapterbadgeHost|ChapterbadgeStats)\b" core/src app/src | grep -vE '/host/(shelfbookend|inkfold|chapterbadge)/'
```
输出：0 行（exit 1）。本单新声明类型在三包目录之外无同名 class / object / enum / interface。

### 3.3 符号层

命令：
```
grep -rnE "\b(BookendSpec|BookendState|ShelfbookendEvent|ShelfbookendMark|ShelfbookendStage|ShelfbookendHost|ShelfbookendStats|Fold|InkfoldState|InkfoldEvent|InkfoldMark|InkfoldStage|InkfoldHost|InkfoldStats|BadgeStateBadge|ChapterbadgeState|ChapterbadgeEvent|ChapterbadgeMark|ChapterbadgeStage|ChapterbadgeHost|ChapterbadgeStats)\b" core/src app/src | grep -vE '/host/(shelfbookend|inkfold|chapterbadge)/'
```
输出：0 行（exit 1）。其中短名 `Fold` 单独复核：`grep -rnE "\bFold\b" core/src app/src --include=*.kt | grep -v /host/inkfold/` 为 0 条。本单新符号在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(shelfbookend|inkfold|chapterbadge)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(shelfbookend|inkfold|chapterbadge)'
```
输出：0 行（exit 1）。`origin/green` 引用存在（a9e6ef9），本单三包 host 路径在远支中不存在。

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
12 件全部 IN-BAND：Model 有效行 27–29、Host 有效行 144–153、Stats 有效行 23–25、Test 有效行 138–173。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`BookendState` / `InkfoldState` / `ChapterbadgeState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：书架分卷挡板位置与倾角接包 A，折痕墨色积深接包 B，目录章节右侧徽记与档位汇总接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；三包新符号均无仓内重名（§3.2），接线单不需要按全限定名消歧。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无源：包 A 空序列 `DataReady` 落 Empty 并计 rejected；包 B 空折痕序列 inkDepth 恒 0、计 empty；包 C 空章节列表驳回落 Empty，全部负下标章节也会剔成 Empty。全程不留空白态或崩溃路径。
2. 越界与非法输入：包 A 书厚双向越界钳到 [3,60]、非有限（NaN / Infinite）厚度拒入落 Failed；包 B 距离双向钳到 [0,60]、积深双向钳到 [0,0.6]、非有限值拒入落 Failed；包 C 非法状态回落 "未读"、负下标剔除、超 300 裁前 300。所有归一不抛异常。
3. 时序与幂等：包 A 重复载入按新序列整体替换书挡与总厚，段累计每落一挡从本书重新起算；包 B 重复 foldIndex 只认先到，重新 `DataReady` 整体替换折痕与积深；包 C 重新 `DataReady` 整体替换徽记与 summary。`Reset` 对三包均幂等回空。
4. 快照回退：三包 `Reset` 均回到初始快照；累计统计不清零，避免复位后观测打点丢失。
5. 时钟边界：本单三包状态迁移不依赖任何墙钟；回放测试可构造任意事件序列，Host 内部不读取系统时间。
6. 整数与浮点边界：包 A 倾角公式全程 Float 运算，段累计 `acc` 为 Float；包 B 暗度均值为 Float / Int 后显式 Float；包 C 计数全为 Int，分档比较无 Int×Long 混算。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（Shelfbookend* / Inkfold* / Chapterbadge*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 clamped / placed / trimmed / rejected / invalid，包 B 记 deduped / clamped / empty / rejected / invalid，包 C 记 invalid / annotated / tie / dropped / trimmed / rejected；对应支路不设的字段不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：47 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。
- 契约偏差记录：
  - 包 A 倾角公式以「落挡前一段累计厚度」为 position（ShelfbookendHost.kt:115、118），使 position 落在 [0,300] 区间、倾角覆盖 (0,0.02]；上钳 0.02 为防御就位。若验收口径要求 position 用落挡后累计值，需回传调度层裁定。
  - 包 A 判据③字面为「累计厚度超过 300mm 落挡」，本单落挡后段累计从本书重新起算（分卷语义）；若要求全书单段累计不重置，需回传裁定。
  - 包 B 均值暗度在公式口径下天然落在 [0,0.6]，均值钳制判定为防御就位；`SetInkDepth` 可在空折痕态生效（判据⑤未限态）。
  - 包 C 批注徽记的状态票计入汇总档位统计（批注优先只体现在徽记显示与 annotated 计数）；若要求批注票排除出 summary 统计，需回传裁定。
  - 三包 Failed 分支无事件入口，按契约四态对称预留。

## 7. 交接

- 待壳层接线：`ShelfbookendHost` / `InkfoldHost` / `ChapterbadgeHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为书架分卷挡板、折痕墨色积深、目录章节徽记域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块提示：包 A `BookendSpec.afterBook` 为 0 基下标，挡板落在该书之前的分卷处；包 B `Fold.distanceMm` 越小墨色越深；包 C `BadgeStateBadge.annotated=true` 时显示 "批注" 徽记，`status` 字段仍保留归一化档位供汇总统计。

## 8. 回执

域: core/host/{shelfbookend,inkfold,chapterbadge}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W436 | 新建 12 | 测试 47 条 | 判废 0 | 对照组 0
