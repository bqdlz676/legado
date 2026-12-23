# 写码报告 W-428 · 批单一单三包（藏书印 / 月相 / 书架隔板）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{bookseal,moonphase,shelfdivider}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1375：
  - 包 A `core/src/main/java/io/legado/app/core/host/bookseal/`：`BooksealModel.kt`（75）、`BooksealHost.kt`（210）、`BooksealStats.kt`（37）；测试 `core/src/test/java/io/legado/app/core/host/bookseal/BooksealHostTest.kt`（168，15 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/moonphase/`：`MoonphaseModel.kt`（64）、`MoonphaseHost.kt`（173）、`MoonphaseStats.kt`（34）；测试 `core/src/test/java/io/legado/app/core/host/moonphase/MoonphaseHostTest.kt`（147，13 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/shelfdivider/`：`ShelfdividerModel.kt`（70）、`ShelfdividerHost.kt`（206）、`ShelfdividerStats.kt`（37）；测试 `core/src/test/java/io/legado/app/core/host/shelfdivider/ShelfdividerHostTest.kt`（154，14 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库、kotlin 浮点成员（`coerceIn` / `isNaN` / `isInfinite`）与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（三包均不携带墙钟时间，Host 不取系统时钟）。
- 单文件物理行 ≤210（硬顶 600）；每包 `@Test` ≥11，合计 42 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录、`core/text/layout`、`core/bubble`、`core/chronicle`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 藏书印（bookseal）

公开签名：
- `data class SealImpression(sizeMm: Float, inkKind: String, chipped: Boolean)`（BooksealModel.kt:18）
- `data class BooksealState(impression: SealImpression?, anchor: String)`（BooksealModel.kt:30）
- `sealed interface BooksealEvent`：`SetSize(mm)` / `SetInk(kind)` / `Stamp` / `Reset`（BooksealModel.kt:37、40、43、46）
- `enum class BooksealRole { PLAIN, CLAMPED, INVALID, CHIPPED, REJECTED, STAMPED }`（BooksealModel.kt:53）
- `enum class BooksealStage { Ready, Degraded, Empty, Failed }`（BooksealModel.kt:71）
- `class BooksealHost`：`dispatch(event): BooksealState`；可读 `state / stage / reason / lastMark / stats`（BooksealHost.kt:56、63、68、73、78）
- `data class BooksealStats(eventTotal, rejectedCount, invalidCount, clampedCount, chippedCount, stampedCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（BooksealStats.kt:12、23、34）

判据编号 ↔ 落点 `文件:行`：
- 判据①（sizeMm 钳到 [8, 40] mm，越界计 clamped）：BooksealHost.kt:27 `SIZE_MIN`、:30 `SIZE_MAX`；:100 `clamped` 判定；:101 `coerceIn(SIZE_MIN, SIZE_MAX)`；:108-111 计入 `clampedCount`。
- 判据②（inkKind 只允许 "朱砂" / "花青" / "墨"，其他回落 "朱砂" 计 invalid）：BooksealHost.kt:42 `INK_WHITELIST`；:128 `valid` 判定；:130-134 非法回落 `DEFAULT_INK` 并计入 `invalidCount`。
- 判据③（chipped 由 sizeMm < 12 自动置 true，计 chipped）：BooksealHost.kt:33 `CHIPPED_BELOW`；:103 `nextChipped`；:108-111 计入 `chippedCount`；:113 写回残缺标记。
- 判据④（`Stamp` 在未设尺寸时被拒，计 rejected）：BooksealHost.kt:148 `sizeMm == null`；:149 走 `reject()`；:185-189 `reject()` 计入 `rejectedCount`。
- 判据⑤（anchor："右下" ≤20 / "右下偏内" >20）：BooksealHost.kt:36 `ANCHOR_SMALL_MAX`；:196-197 `anchorFor`；:206 `publish()` 按当前尺寸落锚点。
- 判据⑥（四态 Ready / Degraded(clamped/invalid/chipped) / Empty(未落印) / Failed）：BooksealHost.kt:175-179 `refreshStage`（Failed 优先 → Empty → Degraded → Ready）；BooksealModel.kt:71 `BooksealStage`。

### 2.2 包 B · 月相（moonphase）

公开签名：
- `data class MoonSpec(dayIndex: Long)`（MoonphaseModel.kt:16）
- `data class MoonState(spec, ageDays: Int, waxing: Boolean, visible: Boolean)`（MoonphaseModel.kt:28）
- `sealed interface MoonphaseEvent`：`SetDay(dayIndex)` / `Reset`（MoonphaseModel.kt:35、38）
- `enum class MoonphaseRole { PLAIN, REJECTED, NEW_MOON, FULL_MOON, IDEMPOTENT }`（MoonphaseModel.kt:45）
- `enum class MoonphaseStage { Ready, Degraded, Empty, Failed }`（MoonphaseModel.kt:65）
- `class MoonphaseHost`：`dispatch(event): MoonState`；可读 `state / stage / reason / lastMark / stats`（MoonphaseHost.kt:45、52、57、62、67）
- `data class MoonphaseStats(eventTotal, rejectedCount, newMoonCount, fullMoonCount, idempotentCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（MoonphaseStats.kt:12、23、34）

判据编号 ↔ 落点 `文件:行`：
- 判据①（dayIndex < 0 被拒，计 rejected）：MoonphaseHost.kt:95 `raw < 0L`；:96 走 `reject()`；:157-161 `reject()` 计入 `rejectedCount`。
- 判据②（ageDays = dayIndex mod 29.53 取整，结果 [0, 29]）：MoonphaseHost.kt:27 `SYNODIC_MONTH`；:107 `% SYNODIC_MONTH`；:108 `toInt().coerceIn(AGE_MIN, AGE_MAX)`（:30 `AGE_MIN`、:33 `AGE_MAX`）。
- 判据③（waxing = ageDays < 15）：MoonphaseHost.kt:36 `WAXING_BELOW`；:110 `waxing = ageDays < WAXING_BELOW`。
- 判据④（新月 0/29 visible=false 计 newMoon；满月 14/15 计 fullMoon，visible=true）：MoonphaseHost.kt:39 `NEW_AGES`、:42 `FULL_AGES`；:111-112 集合判定；:114 `visible = !newMoon`；:117-119 `newMoonCount`；:120-122 `fullMoonCount`。
- 判据⑤（同一 dayIndex 重复下发幂等，计 idempotent）：MoonphaseHost.kt:100-104 同值短路，`idempotentCount+1`、`IDEMPOTENT`，不发新快照。
- 判据⑥（四态 Ready / Degraded(newMoon/fullMoon) / Empty(未设日) / Failed）：MoonphaseHost.kt:149-153 `refreshStage`；MoonphaseModel.kt:65 `MoonphaseStage`。

### 2.3 包 C · 书架隔板（shelfdivider）

公开签名：
- `data class DividerSpec(afterIndex: Int, thicknessDp: Float)`（ShelfdividerModel.kt:18）
- `data class DividerState(specs: List<DividerSpec>, collapsed: Boolean)`（ShelfdividerModel.kt:30）
- `sealed interface ShelfdividerEvent`：`DataReady(groups)` / `SetCollapsed(flag)` / `Reset`（ShelfdividerModel.kt:37、40、43）
- `enum class ShelfdividerRole { PLAIN, DROPPED, CLAMPED, THINNED, DEDUPED, REJECTED }`（ShelfdividerModel.kt:49）
- `enum class ShelfdividerStage { Ready, Degraded, Empty, Failed }`（ShelfdividerModel.kt:69）
- `class ShelfdividerHost`：`dispatch(event): DividerState`；可读 `state / stage / reason / lastMark / stats`（ShelfdividerHost.kt:56、63、68、73、78）
- `data class ShelfdividerStats(eventTotal, rejectedCount, droppedCount, clampedCount, thinnedCount, dedupedCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ShelfdividerStats.kt:12、23、35）

判据编号 ↔ 落点 `文件:行`：
- 判据①（groups ≤ 1 时不放隔板，计 rejected）：ShelfdividerHost.kt:80 `groups.size <= 1`；:81 清空 `kept` 后走 `reject()`；:185-189 `reject()` 计入 `rejectedCount`。
- 判据②（afterIndex 越界丢弃，计 dropped）：ShelfdividerHost.kt:92 `afterIndex < 0 || afterIndex >= groupCount`；:93-95 `dropped += 1` 跳过。
- 判据③（thicknessDp 钳到 [2, 12] dp，越界计 clamped）：ShelfdividerHost.kt:27 `THICK_MIN`、:30 `THICK_MAX`；:107 `coerceIn`；:108-111 计入 `clampedCount`。
- 判据④（折叠态隔板厚度乘 0.5，计 thinned）：ShelfdividerHost.kt:33 `COLLAPSE_FACTOR`；:154 进入折叠态按现存隔板计 `thinnedCount`；:127-129 已折叠态新载入隔板同口径计 `thinnedCount`；:200 展示厚度 `× COLLAPSE_FACTOR`。
- 判据⑤（同 afterIndex 重复保留先到者，计 deduped）：ShelfdividerHost.kt:97 `seen.contains`；:98-100 `deduped += 1` 跳过。
- 判据⑥（四态 Ready / Degraded(dropped/clamped/thinned/deduped) / Empty(无分组) / Failed）：ShelfdividerHost.kt:178-182 `refreshStage`；ShelfdividerModel.kt:69 `ShelfdividerStage`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'bookseal|moonphase|shelfdivider'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/bookseal
core/src/main/java/io/legado/app/core/host/moonphase
core/src/main/java/io/legado/app/core/host/shelfdivider
core/src/test/java/io/legado/app/core/host/bookseal
core/src/test/java/io/legado/app/core/host/moonphase
core/src/test/java/io/legado/app/core/host/shelfdivider
```
仓内无其他同名目录；`core/host/` 下既有子目录未触碰。

### 3.2 类名层

命令：
```
grep -rnE "(class|data class|enum class|sealed interface|interface|object)\s+(SealImpression|BooksealState|BooksealEvent|BooksealRole|BooksealStage|BooksealHost|BooksealStats|MoonSpec|MoonState|MoonphaseEvent|MoonphaseRole|MoonphaseStage|MoonphaseHost|MoonphaseStats|DividerSpec|DividerState|ShelfdividerEvent|ShelfdividerRole|ShelfdividerStage|ShelfdividerHost|ShelfdividerStats)\b" core/src app/src | grep -vE '/host/(bookseal|moonphase|shelfdivider)/'
```
输出：0 行（exit 1）。三包新声明类型在目录之外无同名 class/object/enum/interface。

### 3.3 符号层

命令：
```
grep -rnE "\b(SealImpression|BooksealState|BooksealEvent|BooksealRole|BooksealStage|BooksealHost|BooksealStats|MoonSpec|MoonState|MoonphaseEvent|MoonphaseRole|MoonphaseStage|MoonphaseHost|MoonphaseStats|DividerSpec|DividerState|ShelfdividerEvent|ShelfdividerRole|ShelfdividerStage|ShelfdividerHost|ShelfdividerStats)\b" core/src app/src | grep -vE '/host/(bookseal|moonphase|shelfdivider)/'
```
输出：0 行（exit 1）。本包新符号在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(bookseal|moonphase|shelfdivider)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(bookseal|moonphase|shelfdivider)'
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
12 件全部 IN-BAND：Model 有效行 25–30、Host 有效行 118–154、Stats 有效行 21–23、Test 有效行 128–146。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`BooksealState` / `MoonState` / `DividerState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：书籍详情页闲章/名章落印接包 A，夜间阅读状态栏月相接包 B，书架分组间木质隔板接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Role / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；三包新符号均无仓内重名，接线单不需要按全限定名消歧。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无源：包 A 未设尺寸落 Empty，未设尺寸落印被拒；包 B 未设日落 Empty，负索引驳回；包 C 无分组 / 单组落 Empty，隔板清空。全程不留空白态。
2. 越界与非法输入：包 A 尺寸双向越界钳制、非有限浮点进 Failed；包 B 负索引拒、月龄防御性钳到 [0, 29]；包 C 索引越界丢弃、厚度双向钳制、非有限厚度进 Failed。所有归一不抛异常。
3. 时序与幂等：包 B 同一索引重复下发幂等不下发新快照；包 C 重新 `DataReady` 整体替换隔板序列，已折叠态重载入同样按减薄口径计 thinned；包 A 落印后再改尺寸/泥色按当前配置重绘印面（实现口径见 §6）。
4. 快照回退：三包 `Reset` 均回到初始快照；累计统计不清零，避免复位后观测打点丢失。
5. 时钟边界：本单三包状态迁移不依赖任何墙钟；日期 / 索引由事件携带，回放测试可构造任意事件序列，Host 内部不读取系统时间。
6. 浮点边界：包 A 尺寸、包 C 厚度入参为 NaN / Infinite 时进 Failed 并携带原因；包 B 维度为 Long 无浮点支路。钳制结果一律 `coerceIn` 收口，快照内不出现 NaN。
7. 兜底缺口：包 A `impression` 未落印时为 null，接线侧绘制前需判空；包 C `afterIndex` 合法区间以本次 `DataReady` 传入提案数 N 为基准（[0, N-1]），越界即丢弃。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Role`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（Bookseal* / Moonphase* / Shelfdivider*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 clamped/invalid/chipped/stamped，包 B 记 newMoon/fullMoon/idempotent，包 C 记 dropped/clamped/thinned/deduped；包 A 无幂等支路、包 B 无丢弃/钳制支路，对应字段不设，不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线；`reason` 是 Failed 携带的只读说明，不属于事件集合；包 C `DividerState.specs` 是派生展示视图（折叠态已折算厚度），不参与事件迁移。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：42 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。
- 契约偏差记录：
  - 包 B 入参为 Long，不存在非有限浮点支路，Failed 分支当前无事件入口可触发，为契约对称预留（`reason` 字段保留）；若验收口径要求 Failed 必须由事件直接打穿，需回传调度层裁定。
  - 包 A 重复 `Stamp` 当前按再次接受处理（重复落印计数 `stampedCount`），派单判据④只规定「未设尺寸被拒」，未规定重复落印口径；若验收要求重复落印驳回，需回传调度层裁定后补拒入支路。
  - 包 C `DataReady(groups)` 入参类型为 `List<DividerSpec>`（分组隔板提案），组数基准为提案列表长度；判据①「groups ≤ 1」按列表长度口径落地。
  - 包 B 月龄取整采用 `toInt()` 向零截断，余数 <1 天时月龄归 0（新月边界）；与「四舍五入」口径如有出入，以验收口径为准。

## 7. 交接

- 待壳层接线：`BooksealHost` / `MoonphaseHost` / `ShelfdividerHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为书籍详情页藏书印、夜间状态栏月相、书架分组隔板域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块提示：包 A `SealImpression.inkKind` 取值域为 `朱砂` / `花青` / `墨`，接线侧按泥色选印面色；包 B `MoonState.visible` 已内含新月不可见判定，接线侧无需再按月龄反推；包 C 折叠态厚度已在快照内折算，接线侧不要再乘 0.5。

## 8. 回执

域: core/host/{bookseal,moonphase,shelfdivider}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W428 | 新建 12 | 测试 42 条 | 判废 0 | 对照组 0
