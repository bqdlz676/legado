# 写码报告 W-429 · 批单一单三包（书架条栅 / 翻页墨云 / 书角折页）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{shelfslat,inkcloud,bookcorner}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1392：
  - 包 A `core/src/main/java/io/legado/app/core/host/shelfslat/`：`ShelfslatModel.kt`（67）、`ShelfslatHost.kt`（212）、`ShelfslatStats.kt`（33）；测试 `core/src/test/java/io/legado/app/core/host/shelfslat/ShelfslatHostTest.kt`（146，13 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/inkcloud/`：`InkcloudModel.kt`（70）、`InkcloudHost.kt`（211）、`InkcloudStats.kt`（35）；测试 `core/src/test/java/io/legado/app/core/host/inkcloud/InkcloudHostTest.kt`（146，13 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/bookcorner/`：`BookcornerModel.kt`（73）、`BookcornerHost.kt`（222）、`BookcornerStats.kt`（37）；测试 `core/src/test/java/io/legado/app/core/host/bookcorner/BookcornerHostTest.kt`（140，12 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库、`kotlin.math`（`min`）与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（三包均不读取墙钟，扩散与折角状态由事件携带）。
- 单文件物理行 ≤222（硬顶 600）；每包 `@Test` 12–13 条，合计 38 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录、`core/text/layout`、`core/bubble`、`core/chronicle`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 书架条栅（shelfslat）

公开签名：
- `data class SlatSpec(index: Int, spacingDp: Float)`（ShelfslatModel.kt:14）
- `data class ShelfslatState(specs: List<SlatSpec>, dim: Float)`（ShelfslatModel.kt:25）
- `sealed interface ShelfslatEvent`：`DataReady(count)` / `SetSpacing(dp)` / `Reset`（ShelfslatModel.kt:31）
- `enum class ShelfslatMark { PLAIN, CLAMPED, TRIMMED, REJECTED, INVALID }`（ShelfslatModel.kt:44）
- `enum class ShelfslatStage { Ready, Degraded, Empty, Failed }`（ShelfslatModel.kt:62）
- `class ShelfslatHost`：`dispatch(event): ShelfslatState`；可读 `state / stage / reason / lastMark / stats`（ShelfslatHost.kt:23、52、56、60、64、68、87）
- `data class ShelfslatStats(eventTotal, rejectedCount, clampedCount, trimmedCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ShelfslatStats.kt:12、21、31）

判据编号 ↔ 落点 `文件:行`：
- 判据①（count ≤ 0 不放条栅计 rejected）：ShelfslatHost.kt:101 `count <= 0` 拒入分支；ShelfslatHost.kt:197 `reject()` 计入 `rejectedCount`。
- 判据②（spacingDp 钳到 [8, 48] dp，越界计 clamped）：ShelfslatHost.kt:28/31 上下限常量；ShelfslatHost.kt:146 越界判定；ShelfslatHost.kt:147 `coerceIn(SPACING_MIN, SPACING_MAX)`；ShelfslatHost.kt:156 计入 `clampedCount`。
- 判据③（书数越多条距越密：实际条距 = base × (1 − min(0.5, count/60))）：ShelfslatHost.kt:179 `densityFactor`；ShelfslatHost.kt:181 `count.toFloat() / DENSITY_BOOKS`；ShelfslatHost.kt:182 `1f - min(DENSITY_CAP, ratio)`；ShelfslatHost.kt:106 载入时折减；ShelfslatHost.kt:150 改条距后按当前书数重算。
- 判据④（dim 钳到 [0, 0.4]，越界计 clamped）：ShelfslatHost.kt:33 `DIM_MAX`；ShelfslatHost.kt:109 原始明暗 `count/100`；ShelfslatHost.kt:110 越界判定；ShelfslatHost.kt:111 `coerceIn(0f, DIM_MAX)`；ShelfslatHost.kt:122 计入 `clampedCount`。
- 判据⑤（条数上限 32，超出只保留前 32 条计 trimmed）：ShelfslatHost.kt:36 `MAX_SPECS`；ShelfslatHost.kt:117 超限判定；ShelfslatHost.kt:118 `subList(0, MAX_SPECS)`；ShelfslatHost.kt:126 计入 `trimmedCount`。
- 判据⑥（四态 Ready / Degraded(clamped/trimmed) / Empty(无书) / Failed）：ShelfslatHost.kt:184-190 `refreshStage`（Failed 优先 → Empty → Degraded → Ready）；ShelfslatModel.kt:62 `ShelfslatStage`。Failed 由非有限浮点条距触发，见 ShelfslatHost.kt:143-145、203-208。

### 2.2 包 B · 翻页墨云（inkcloud）

公开签名：
- `data class CloudLayer(radius: Float, density: Float)`（InkcloudModel.kt:14）
- `data class CloudState(layers: List<CloudLayer>, spread: Float)`（InkcloudModel.kt:25）
- `sealed interface InkcloudEvent`：`DataReady(layers)` / `Expand(delta)` / `Reset`（InkcloudModel.kt:31）
- `enum class InkcloudMark { PLAIN, CLAMPED, DEDUPED, TRIMMED, REJECTED, INVALID }`（InkcloudModel.kt:44）
- `enum class InkcloudStage { Ready, Degraded, Empty, Failed }`（InkcloudModel.kt:65）
- `class InkcloudHost`：`dispatch(event): CloudState`；可读 `state / stage / reason / lastMark / stats`（InkcloudHost.kt:22、42、46、50、54、58、71）
- `data class InkcloudStats(eventTotal, rejectedCount, clampedCount, dedupedCount, trimmedCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（InkcloudStats.kt:12）

判据编号 ↔ 落点 `文件:行`：
- 判据①（radius / density 各钳到 [0, 1]，越界各计 clamped）：InkcloudHost.kt:28-34 上下限常量；InkcloudHost.kt:98 半径越界判定；InkcloudHost.kt:101 浓度越界判定；InkcloudHost.kt:104-107 两处 `coerceIn`；InkcloudHost.kt:125 计入 `clampedCount`（按越界字段逐条累加）。
- 判据②（同一 radius 重复保留 density 大者计 deduped）：InkcloudHost.kt:110 命中既有半径；InkcloudHost.kt:112 `deduped += 1`；InkcloudHost.kt:113-115 密度大者覆盖；InkcloudHost.kt:129 计入 `dedupedCount`。
- 判据③（layers 按 radius 升序稳定排序）：InkcloudHost.kt:119 `sortedWith(compareBy { it.radius })`。
- 判据④（Expand 使 spread 累加 delta，钳到 [0, 1]，delta ≤0 被拒计 rejected）：InkcloudHost.kt:155 `delta <= 0f` 拒入；InkcloudHost.kt:158 累加原始值；InkcloudHost.kt:159 封顶判定；InkcloudHost.kt:160 `coerceIn(SPREAD_MIN, SPREAD_MAX)`；InkcloudHost.kt:163 封顶计入 `clampedCount`；InkcloudHost.kt:196 `reject()` 计入 `rejectedCount`。
- 判据⑤（超过 6 层只保留 radius 最大的 6 层计 trimmed）：InkcloudHost.kt:37 `MAX_LAYERS`；InkcloudHost.kt:120 超限判定；InkcloudHost.kt:121 `takeLast(MAX_LAYERS)`；InkcloudHost.kt:133 计入 `trimmedCount`。
- 判据⑥（四态 Ready / Degraded(clamped/deduped/trimmed) / Empty(无层) / Failed）：InkcloudHost.kt:183-189 `refreshStage`（Failed 优先 → Empty → Degraded → Ready）；InkcloudModel.kt:65 `InkcloudStage`。Failed 由非有限浮点层触发，见 InkcloudHost.kt:88-93、201-206。

### 2.3 包 C · 书角折页（bookcorner）

公开签名：
- `data class CornerSpec(angleDeg: Float, marked: Boolean)`（BookcornerModel.kt:14）
- `data class CornerState(spec: CornerSpec, foldable: Boolean)`（BookcornerModel.kt:25）
- `sealed interface BookcornerEvent`：`SetAngle(deg)` / `SetMarked(flag)` / `Reset`（BookcornerModel.kt:31）
- `enum class BookcornerMark { PLAIN, CLAMPED, FORCED, CLEARED, IDEMPOTENT, REJECTED, INVALID }`（BookcornerModel.kt:44）
- `enum class BookcornerStage { Ready, Degraded, Empty, Failed }`（BookcornerModel.kt:68）
- `class BookcornerHost`：`dispatch(event): CornerState`；可读 `state / stage / reason / lastMark / stats`（BookcornerHost.kt:22、36、40、44、48、52、74）
- `data class BookcornerStats(eventTotal, rejectedCount, clampedCount, forcedCount, clearedCount, idempotentCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（BookcornerStats.kt:12、23、35）

判据编号 ↔ 落点 `文件:行`：
- 判据①（angleDeg 钳到 [0, 180]，越界计 clamped）：BookcornerHost.kt:28/31 上下限；BookcornerHost.kt:101 越界判定；BookcornerHost.kt:102 `coerceIn(ANGLE_MIN, ANGLE_MAX)`；BookcornerHost.kt:116 计入 `clampedCount`。
- 判据②（已标记时角度强制 180 计 forced）：BookcornerHost.kt:32 `FULL_FOLD`；BookcornerHost.kt:104 角度支路 forced 判定；BookcornerHost.kt:105 标记态取 180；BookcornerHost.kt:118-120 计入 `forcedCount`；BookcornerHost.kt:153-157 标记支路强制满折。
- 判据③（无书况信息时 foldable=false 且角度恒 0 计 rejected）：BookcornerHost.kt:62 `conditionKnown` 门槛；BookcornerHost.kt:142 未携入书况时 `reject()`；BookcornerHost.kt:207 `reject()` 计入 `rejectedCount`；初始快照 BookcornerHost.kt:36 `foldable=false`、角度 0；BookcornerHost.kt:199 Empty 判定。
- 判据④（角度为 0 时 marked 一律回落 false 计 cleared）：BookcornerHost.kt:106 角度归零判定；BookcornerHost.kt:107 标记回落；BookcornerHost.kt:122-124 计入 `clearedCount`；BookcornerHost.kt:150-152 标记支路归零清标。
- 判据⑤（连续相同角度幂等计 idempotent）：BookcornerHost.kt:90 上一条原始角度留存；BookcornerHost.kt:96 命中相同角度计入 `idempotentCount`；BookcornerHost.kt:97 `IDEMPOTENT` 标记，状态不改。
- 判据⑥（四态 Ready / Degraded(clamped/forced/cleared) / Empty(无书况) / Failed）：BookcornerHost.kt:194-201 `refreshStage`（Failed 优先 → Empty → Degraded → Ready）；BookcornerModel.kt:68 `BookcornerStage`。Failed 由非有限浮点角度触发，见 BookcornerHost.kt:87-89、211-216。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'shelfslat|inkcloud|bookcorner'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/bookcorner
core/src/main/java/io/legado/app/core/host/inkcloud
core/src/main/java/io/legado/app/core/host/shelfslat
core/src/test/java/io/legado/app/core/host/bookcorner
core/src/test/java/io/legado/app/core/host/inkcloud
core/src/test/java/io/legado/app/core/host/shelfslat
```
仓内无其他同名目录；`core/host/` 下既有子目录未触碰。

### 3.2 类名层

命令：
```
grep -rnE '(class|data class|enum class|sealed interface|object)\s+(SlatSpec|ShelfslatState|ShelfslatEvent|ShelfslatMark|ShelfslatStage|ShelfslatHost|ShelfslatStats|CloudLayer|CloudState|InkcloudEvent|InkcloudMark|InkcloudStage|InkcloudHost|InkcloudStats|CornerSpec|CornerState|BookcornerEvent|BookcornerMark|BookcornerStage|BookcornerHost|BookcornerStats)\b' core/src app/src | grep -vE '/host/(shelfslat|inkcloud|bookcorner)/'
```
输出：0 行（exit 1）。三包新声明类型在目录之外无同名 class/object/enum/interface。

### 3.3 符号层

命令：
```
grep -rnE '\b(SlatSpec|ShelfslatState|ShelfslatEvent|ShelfslatMark|ShelfslatStage|ShelfslatHost|ShelfslatStats|CloudLayer|CloudState|InkcloudEvent|InkcloudMark|InkcloudStage|InkcloudHost|InkcloudStats|CornerSpec|CornerState|BookcornerEvent|BookcornerMark|BookcornerStage|BookcornerHost|BookcornerStats)\b' core/src app/src | grep -vE '/host/(shelfslat|inkcloud|bookcorner)/'
```
输出：0 行（exit 1）。本包新符号在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(shelfslat|inkcloud|bookcorner)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green 与 origin/green-next，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(shelfslat|inkcloud|bookcorner)'
git ls-tree -r --name-only origin/green-next | grep -E 'core/host/(shelfslat|inkcloud|bookcorner)'
```
输出：两支均 0 行（exit 1）。本单三包 host 路径在远支中不存在。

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
12 件全部 IN-BAND：Model 有效行 27–29、Host 有效行 144–159、Stats 有效行 19–23、Test 有效行 123–128。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`ShelfslatState` / `CloudState` / `CornerState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：封面网格底衬接包 A（按书架书数密度决定条距与背板明暗），翻页转场接包 B（按浓度与扩散半径分层晕墨），封面折角装饰接包 C（按书况与标记状态决定翻折角度）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；三包新符号均无仓内重名，接线单不需要按全限定名消歧。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无源：包 A 未下发书数时落 Empty，`count ≤ 0` 一律拒入不生条栅；包 B 未载入墨层时落 Empty，`Expand` 仍可累加扩散幅度但快照无层；包 C 未携入书况时落 Empty，`SetMarked` 被拒、`foldable=false`、角度恒 0。全程不留空白态。
2. 越界与非法输入：包 A 条距双向钳制、明暗封顶 0.4、非有限条距进 Failed；包 B 半径 / 浓度双向钳制、扩散封顶 1、非正增量拒入、非有限层进 Failed；包 C 角度双向钳制、非有限角度进 Failed。所有归一不抛异常，快照内不出现 NaN。
3. 时序与幂等：包 A 先设条距后下书数，基础条距保留并参与密度折减；改条距后既有条栅按当前书数重算；包 B 去重先于排序与裁剪，排序稳定不破坏同半径留存顺序；包 C 首条角度事件视为书况携入，连续相同角度幂等不改状态，`Reset` 清掉书况门槛。
4. 快照回退：三包 `Reset` 均回到初始快照；累计统计不清零，避免复位后观测打点丢失。
5. 时钟边界：本单三包状态迁移不依赖任何墙钟；包 B 的扩散只由 `Expand(delta)` 事件携带，回放测试可构造任意事件序列，Host 内部不读取系统时间。
6. 浮点边界：三包入参为 NaN / Infinite 时进 Failed 并携带原因；条距、明暗、半径、浓度、扩散、折角结果一律 `coerceIn` 收口，快照内不出现 NaN。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（Shelfslat* / Inkcloud* / Bookcorner*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 clamped / trimmed / rejected，包 B 记 clamped / deduped / trimmed / rejected，包 C 记 clamped / forced / cleared / idempotent / rejected；包 A 无去重支路、包 B 无幂等支路，对应字段不设，不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线；`reason` 是 Failed 携带的只读说明，不属于事件集合。
- 口径偏差：包 C 派单事件集合未单列「携入书况」事件，本实现以首条被接受的 `SetAngle` 作为书况携入时点（`conditionKnown` 置位）；`SetMarked` 在书况携入前被拒，对应判据③的可达拒入路径。若验收口径要求另设独立 `Present` 事件，需回传调度层裁定。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：38 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。
- 契约偏差记录：包 A 判据④的明暗由书数密度派生（`count/100` 折算后钳到 [0, 0.4]），派单事件未单列设明暗事件；包 C 判据③的书况门槛由首条 `SetAngle` 携入（见 §5.3）。若验收口径要求明暗 / 书况由独立事件携带，需回传调度层裁定。

## 7. 交接

- 待壳层接线：`ShelfslatHost` / `InkcloudHost` / `BookcornerHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为封面网格底衬域、翻页墨云转场域、封面折角装饰域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块提示：包 A `ShelfslatState.specs` 与 `dim` 同快照，接线侧画底衬时应按当前书数与基础条距重算；包 B `CloudState.layers` 已按半径升序，渲染由内向外取层即可；包 C `CornerState.foldable` 在无书况时恒 false，接线侧勿把 Empty 快照的角度 0 误读成「折角已放平」。

## 8. 回执

域: core/host/{shelfslat,inkcloud,bookcorner}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W429 | 新建 12 | 测试 38 条 | 判废 0 | 对照组 0
