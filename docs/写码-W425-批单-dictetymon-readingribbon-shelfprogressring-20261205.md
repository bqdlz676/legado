# 写码报告 W-425 · 批单一单三包（词源链 / 丝带书签 / 书架进度环）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{dictetymon,readingribbon,shelfprogressring}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1300：
  - 包 A `core/src/main/java/io/legado/app/core/host/dictetymon/`：`DictetymonModel.kt`（60）、`DictetymonHost.kt`（156）、`DictetymonStats.kt`（34）；测试 `core/src/test/java/io/legado/app/core/host/dictetymon/DictetymonHostTest.kt`（178，15 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/readingribbon/`：`ReadingribbonModel.kt`（56）、`ReadingribbonHost.kt`（182）、`ReadingribbonStats.kt`（32）；测试 `core/src/test/java/io/legado/app/core/host/readingribbon/ReadingribbonHostTest.kt`（181，16 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/shelfprogressring/`：`ShelfprogressringModel.kt`（57）、`ShelfprogressringHost.kt`（180）、`ShelfprogressringStats.kt`（34）；测试 `core/src/test/java/io/legado/app/core/host/shelfprogressring/ShelfprogressringHostTest.kt`（150，14 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库、`kotlin.math`（`round` / `floor`）与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（三包均不携带时间量，Host 不取系统时钟，KDoc 未写 `System.currentTimeMillis`）。
- 单文件物理行 ≤182（硬顶 600）；每包 `@Test` ≥11，合计 45 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录、`core/text/layout`、`core/bubble`、`core/chronicle`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 词源代际链（dictetymon）

公开签名：
- `data class EtymonStep(era: String, gloss: String)`（DictetymonModel.kt:14）
- `data class EtymonState(word: String, steps: List<EtymonStep>, collapsed: Boolean)`（DictetymonModel.kt:23）
- `sealed interface EtymonEvent`：`Load(word, steps)` / `ToggleCollapse` / `Reset`（DictetymonModel.kt:30）
- `enum class EtymonMark { PLAIN, REJECTED, DROPPED, INVALID, TOGGLED }`（DictetymonModel.kt:46）
- `enum class EtymonStage { Ready, Degraded, Empty, Failed }`（DictetymonModel.kt:55）
- `class DictetymonHost`：`dispatch(event): EtymonState`；可读 `state / stage / reason / lastMark / stats`（DictetymonHost.kt:24、28、32、36、40）
- `data class DictetymonStats(eventTotal, rejectedCount, invalidCount, droppedCount, toggledCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（DictetymonStats.kt:11、21、32）

判据编号 ↔ 落点 `文件:行`：
- 判据①（word 空白整链不可用，`ToggleCollapse` 被拒计 rejected）：DictetymonHost.kt:63-71 空白词条清空快照落 Empty、`rejectedCount+1`；DictetymonHost.kt:122-126 无词条时折叠切换被拒、`REJECTED`、`rejectedCount+1`。
- 判据②（steps 空白 gloss 的步骤被过滤计 dropped）：DictetymonHost.kt:80-82 空释义节点 `mapNotNull` 剔除、`dropped += 1`；DictetymonHost.kt:95-97 累计 `droppedCount`。
- 判据③（era 只允许 本义 / 引申 / 假借 / 通假，其他回落「引申」计 invalid）：DictetymonHost.kt:151 白名单 `VALID_ERAS`；DictetymonHost.kt:85 白名单外回落 `FALLBACK_ERA`；DictetymonHost.kt:87-89 计 `invalid += 1`；DictetymonHost.kt:98-100 累计 `invalidCount`。
- 判据④（steps 为空但 word 非空 → Empty；steps 非空 → Ready）：DictetymonHost.kt:112-116 `normalized.isEmpty()` 落 Empty，有节点按 Degraded / Ready 收口。
- 判据⑤（`ToggleCollapse` 幂等翻转并计 toggled）：DictetymonHost.kt:128-133 `collapsed = !collapsed`、`TOGGLED`、`toggledCount+1`。
- 判据⑥（三态 Ready / Degraded(有 dropped/invalid) / Empty(无词) / Failed）：DictetymonHost.kt:112-116 状态收口；DictetymonModel.kt:55 `EtymonStage`。本包事件集合内无失败入口，Failed 为契约对称预留，当前不可达（见 §6）。

### 2.2 包 B · 丝带书签（readingribbon）

公开签名：
- `data class RibbonSpec(progress: Float, lengthDp: Float, knot: Float)`（ReadingribbonModel.kt:12）
- `data class RibbonState(spec: RibbonSpec, colorKind: String)`（ReadingribbonModel.kt:21）
- `sealed interface RibbonEvent`：`SetProgress(p)` / `SetColor(kind)` / `Reset`（ReadingribbonModel.kt:27）
- `enum class RibbonMark { PLAIN, REJECTED, CLAMPED, INVALID }`（ReadingribbonModel.kt:43）
- `enum class RibbonStage { Ready, Degraded, Empty, Failed }`（ReadingribbonModel.kt:51）
- `class ReadingribbonHost`：`dispatch(event): RibbonState`；可读 `state / stage / reason / lastMark / stats`（ReadingribbonHost.kt:24、31、35、39、43）
- `data class ReadingribbonStats(eventTotal, rejectedCount, invalidCount, clampedCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ReadingribbonStats.kt:11、20、30）

判据编号 ↔ 落点 `文件:行`：
- 判据①（progress 钳到 [0,1]，越界计 clamped）：ReadingribbonHost.kt:87-89 `coerceIn(0f, 1f)` 与越界判定。
- 判据②（lengthDp = 40 + progress × 160，结果钳到 [40,200]）：ReadingribbonHost.kt:91-94 公式 `LEN_BASE + progress * LEN_SLOPE`，防御性 `coerceIn(LEN_MIN, LEN_MAX)`。
- 判据③（knot 位置 = progress 本身，钳到 [0.05,0.95] 计 clamped）：ReadingribbonHost.kt:96-98 `coerceIn(KNOT_MIN, KNOT_MAX)`，贴边判定并入 `clamped`。
- 判据④（colorKind 只允许 朱 / 靛 / 墨 / 金，其他回落「朱」计 invalid）：ReadingribbonHost.kt:177 白名单 `VALID_COLORS`；ReadingribbonHost.kt:117-123 非法回落 `FALLBACK_COLOR`、`invalidCount+1`、`INVALID`。
- 判据⑤（进度回退：新 progress < 旧 progress 被拒计 rejected）：ReadingribbonHost.kt:81-83 回退判定、`REJECTED`、`rejectedCount+1`，快照与已接受进度不动。
- 判据⑥（三态 Ready / Degraded(有 clamped/invalid) / Empty(未设进度) / Failed）：ReadingribbonHost.kt:153-158 `refreshStage`（Failed 优先 → Empty → Degraded → Ready）；ReadingribbonModel.kt:51 `RibbonStage`。Failed 由非有限浮点（NaN / ±Infinite）触发，ReadingribbonHost.kt:70-76；后续合法进度可覆盖恢复，配色事件不得把 Failed 降级（ReadingribbonHost.kt:129-131）。

### 2.3 包 C · 书架进度环（shelfprogressring）

公开签名：
- `data class RingSpec(read: Int, total: Int, snapped: Boolean)`（ShelfprogressringModel.kt:11）
- `data class RingState(spec: RingSpec, arcTurns: Int)`（ShelfprogressringModel.kt:21）
- `sealed interface RingEvent`：`SetRead(read, total)` / `SetSnapped(flag)` / `Reset`（ShelfprogressringModel.kt:27）
- `enum class RingMark { PLAIN, REJECTED, CLAMPED, SNAPPED, REMAPPED }`（ShelfprogressringModel.kt:43）
- `enum class RingStage { Ready, Degraded, Empty, Failed }`（ShelfprogressringModel.kt:52）
- `class ShelfprogressringHost`：`dispatch(event): RingState`；可读 `state / stage / reason / lastMark / stats`（ShelfprogressringHost.kt:26、33、37、41、45）
- `data class ShelfprogressringStats(eventTotal, rejectedCount, clampedCount, snappedCount, remappedCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ShelfprogressringStats.kt:11、21、32）

判据编号 ↔ 落点 `文件:行`：
- 判据①（total ≤ 0 视为未开卷，环不可用计 rejected）：ShelfprogressringHost.kt:71-77 拒绝入快照、`REJECTED`、`rejectedCount+1`，无记录时落 Empty。
- 判据②（read 钳到 [0,total]，越界计 clamped）：ShelfprogressringHost.kt:91-96 越界判定、`coerceIn(0, total)`、`clampedCount+1`。
- 判据③（snapped=true 时 arcTurns 吸附到 12 等分，四舍五入到最近 1/12 计 snapped；否则原样取整）：ShelfprogressringHost.kt:160-164 `computeTurns`，吸附档 `round(raw).toInt()`，非吸附档 `floor(raw).toInt()`；ShelfprogressringHost.kt:101-104 吸附档计 `snappedCount`。
- 判据④（arcTurns 恒在 [0,12]）：ShelfprogressringHost.kt:164 `coerceIn(0, TURNS_MAX)`，`TURNS_MAX = 12`（:178）。
- 判据⑤（total 变化时 read 按比例重算并计 remapped）：ShelfprogressringHost.kt:83-89 按旧比例 `round(ratio * total)` 重算、`REMAPPED`、`remappedCount+1`，入参 read 让位给重算值。
- 判据⑥（三态 Ready / Degraded(有 clamped/remapped) / Empty(未开卷) / Failed）：ShelfprogressringHost.kt:168-173 `refreshStage`（Empty → Degraded → Ready）；ShelfprogressringModel.kt:52 `RingStage`。本包入参为 Int 域，无自然失败支路，Failed 为契约对称预留，当前不可达（见 §6）。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'dictetymon|readingribbon|shelfprogressring'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/dictetymon
core/src/main/java/io/legado/app/core/host/readingribbon
core/src/main/java/io/legado/app/core/host/shelfprogressring
core/src/test/java/io/legado/app/core/host/dictetymon
core/src/test/java/io/legado/app/core/host/readingribbon
core/src/test/java/io/legado/app/core/host/shelfprogressring
```
仓内无其他同名目录；`core/host/` 下既有子目录未触碰。

### 3.2 类名层

命令：
```
grep -rnE '(class|data class|enum class|sealed interface|object)\s+(EtymonStep|EtymonState|EtymonEvent|EtymonMark|EtymonStage|DictetymonHost|DictetymonStats|RibbonSpec|RibbonState|RibbonEvent|RibbonMark|RibbonStage|ReadingribbonHost|ReadingribbonStats|RingSpec|RingState|RingEvent|RingMark|RingStage|ShelfprogressringHost|ShelfprogressringStats)\b' core/src app/src | grep -vE '/host/(dictetymon|readingribbon|shelfprogressring)/'
```
输出（仓内既有同名声明，均为跨包 / 嵌套，非同包重名）：
```
core/src/main/java/io/legado/app/core/render/PaperAgingMark.kt:123:        data class RingMark(val ring: WaterRing) : AgingMark {
core/src/main/java/io/legado/app/core/text/layout/ribbon/RibbonSpec.kt:20:data class RibbonSpec(
```
说明：`RingMark` 为 `PaperAgingMarkContract.AgingMark` 的嵌套成员，限定名访问，与本包顶层 `RingMark` 不构成同包重名；`RibbonSpec` 位于 `io.legado.app.core.text.layout.ribbon` 包，与本包 `io.legado.app.core.host.readingribbon` 跨包并存，命名由派单契约指定，接线侧不得 wildcard import 两个包。

### 3.3 符号层

命令：
```
grep -rnE '\b(EtymonStep|EtymonState|EtymonEvent|EtymonMark|EtymonStage|DictetymonHost|DictetymonStats|RibbonSpec|RibbonState|RibbonEvent|RibbonMark|RibbonStage|ReadingribbonHost|ReadingribbonStats|RingSpec|RingState|RingEvent|RingMark|RingStage|ShelfprogressringHost|ShelfprogressringStats)\b' core/src app/src | grep -vE '/host/(dictetymon|readingribbon|shelfprogressring)/'
```
输出：除 §3.2 两处既有同名类型的自引用外，本包新符号在三包目录之外零外部引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(dictetymon|readingribbon|shelfprogressring)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green 与 origin/green-next，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(dictetymon|readingribbon|shelfprogressring)'
git ls-tree -r --name-only origin/green-next | grep -E 'core/host/(dictetymon|readingribbon|shelfprogressring)'
```
输出：均 0 行（exit 1）。本单三包 host 路径在远支中不存在。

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
python3 data_scripts/check-orphan-entries.py --roots <三个 main 目录> --globs '*.kt' --list
```
末行原文：
```
扫描声明 18 个；无外部引用 18 个：
```
补充：18 个新公开符号暂无生产调用方，属新层未接线预期，待壳层接线单收口（见 §7）。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 27–28、Host 有效行 111–128、Stats 有效行 19–21、Test 有效行 130–153。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`EtymonState` / `RibbonState` / `RingState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：查词面板下沿词源链接包 A，阅读页书脊丝带装饰接包 B，书架封面左下角进度环接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；三包新符号均无仓内同包重名，接线单不需要按全限定名消歧。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无源：包 A 未设词条时落 Empty，空白词条载入清空整链，`ToggleCollapse` 一律驳回；包 B 未设进度落 Empty，配色先于进度选择也会保留到首次挂带；包 C 未开卷落 Empty，`SetSnapped` 先存开关、弧长留待首次 `SetRead` 计算。全程不留空白态、不抛异常。
2. 越界与非法输入：包 A 空白释义剔除、非法代际回落「引申」；包 B 进度双向钳制、带长 / 打结位置防御性钳制、非法配色回落「朱」、NaN / ±Infinite 进 Failed；包 C 总页数 ≤0 拒绝、已读页钳到 [0,total]、弧长钳到 [0,12]。所有归一不抛异常。
3. 时序与幂等：包 A 折叠切换幂等可逆，再次载入词条保留既有折叠态；包 B 进度只进不退，回退事件驳回且不动快照；Failed 态下配色事件不降级，合法进度可覆盖恢复；包 C 总量变化按旧比例重算已读，重算后再做越界钳制；吸附开关在开卷前后切换都会重算弧长。
4. 快照回退：三包 `Reset` 均回到初始快照；累计统计不清零，避免复位后观测打点丢失。
5. 时钟边界：本单三包状态迁移不依赖任何墙钟；回放测试可构造任意事件序列，Host 内部不读取系统时间。
6. 浮点 / 整数边界：包 B 入参先判有限再归一，快照内不出现 NaN；包 C 入参为 Int，折算十二分位时显式 `toFloat()`，`round` / `floor` 结果再 `toInt()`，无 Int×Long、Int/Float 混算隐式转换支路。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（Etymon* / Ribbon* / Ring*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 rejected / invalid / dropped / toggled，包 B 记 rejected / invalid / clamped，包 C 记 rejected / clamped / snapped / remapped；包 A 无钳制支路、包 B 无丢弃 / 吸附支路、包 C 无非法配色支路，对应字段不设，不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线；`reason` 是 Failed 携带的只读说明，不属于事件集合。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：45 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。
- 契约偏差记录：包 A 与包 C 事件集合内无独立失败入口，Failed 分支为契约对称预留、当前不可达；包 B Failed 由非有限浮点触发，已自测覆盖失败、恢复、配色不降级三条支路。若验收口径要求 A / C 两条 Failed 支路必须由事件直接打穿，需回传调度层裁定是否补失败事件。
- 跨包同名提示：`RibbonSpec` 与 `core/text/layout/ribbon/RibbonSpec.kt` 跨包同名、`RingMark` 与 `render/PaperAgingMark.kt` 嵌套成员同名；均非同包重名，类型副本巡检器列为惯例名待复核候选，未计硬冲突。接线单须避免两包通配 import 并存。

## 7. 交接

- 待壳层接线：`DictetymonHost` / `ReadingribbonHost` / `ShelfprogressringHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为查词词源链、书脊丝带书签、书架封面进度环域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块提示：包 A 链上节点顺序即代际先后，Host 不重排；包 B `RibbonSpec.lengthDp` 单位为 dp，打结位置 `knot` 为相对书脊的归一位置；包 C `arcTurns` 为十二分位格数（0–12），画环时按 `arcTurns / 12` 折算弧长。

## 8. 回执

域: core/host/{dictetymon,readingribbon,shelfprogressring}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W425 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0
