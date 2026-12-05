# 写码报告 W-430 · 批单一单三包（墨滴投影 / 印匣抽屉 / 折页阅读）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{inkdropshadow,sealcase,readingfold}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1403：
  - 包 A `core/src/main/java/io/legado/app/core/host/inkdropshadow/`：`InkdropshadowModel.kt`（71）、`InkdropshadowHost.kt`（198）、`InkdropshadowStats.kt`（37）；测试 `core/src/test/java/io/legado/app/core/host/inkdropshadow/InkdropshadowHostTest.kt`（161，14 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/sealcase/`：`SealcaseModel.kt`（74）、`SealcaseHost.kt`（200）、`SealcaseStats.kt`（39）；测试 `core/src/test/java/io/legado/app/core/host/sealcase/SealcaseHostTest.kt`（152，12 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/readingfold/`：`ReadingfoldModel.kt`（74）、`ReadingfoldHost.kt`（209）、`ReadingfoldStats.kt`（37）；测试 `core/src/test/java/io/legado/app/core/host/readingfold/ReadingfoldHostTest.kt`（151，13 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（三包均不读取墙钟，时长 / 行数由事件携带）。
- 单文件物理行 ≤209（硬顶 600）；每包 `@Test` ≥11，合计 39 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录、`core/text/layout`、`core/bubble`、`core/chronicle`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 墨滴投影（inkdropshadow）

公开签名：
- `data class DropShadow(cx: Float, cy: Float, rx: Float)`（InkdropshadowModel.kt:18）
- `data class DropshadowState(shadows: List<DropShadow>, opacity: Float)`（InkdropshadowModel.kt:30）
- `sealed interface DropshadowEvent`：`Drop(cx, cy, rx)` / `Fade(delta)` / `Reset`（InkdropshadowModel.kt:37）
- `enum class DropshadowMark { PLAIN, CLAMPED, DISPLACED, REJECTED, CLEARED, INVALID }`（InkdropshadowModel.kt:49）
- `enum class DropshadowStage { Ready, Degraded, Empty, Failed }`（InkdropshadowModel.kt:70）
- `class InkdropshadowHost`：`dispatch(event): DropshadowState`；可读 `state / stage / reason / lastMark / stats`（InkdropshadowHost.kt:56、63、67、71、75）
- `data class InkdropshadowStats(eventTotal, rejectedCount, invalidCount, clampedCount, displacedCount, clearedCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（InkdropshadowStats.kt:12、23、35）

判据编号 ↔ 落点 `文件:行`：
- 判据①（cx/cy 钳到 [0,1]，rx 钳到 [0,0.5]，越界字段各计 clamped）：InkdropshadowHost.kt:96 `cx.coerceIn(0,1)`；InkdropshadowHost.kt:100 `cy.coerceIn(0,1)`；InkdropshadowHost.kt:104 `rx.coerceIn(0,0.5)`；InkdropshadowHost.kt:97/101/105 逐字段越界判定；InkdropshadowHost.kt:115 计入 `clampedCount`。
- 判据②（同时最多 3 个投影，超出时最早的消散计 displaced）：InkdropshadowHost.kt:110 超量计数；InkdropshadowHost.kt:111 按插入序剔除最早一滴；InkdropshadowHost.kt:119 计入 `displacedCount`；InkdropshadowHost.kt:123 `DISPLACED` 标记。
- 判据③（opacity 随 Fade 递减 delta 并钳到 [0,1]，delta ≤0 被拒计 rejected）：InkdropshadowHost.kt:143 `delta <= 0f` 拒入；InkdropshadowHost.kt:144 `reject()`；InkdropshadowHost.kt:146 递减后 `coerceIn(0,1)`。
- 判据④（opacity 归 0 时清空 shadows 计 cleared）：InkdropshadowHost.kt:148 浓度归零判定；InkdropshadowHost.kt:149 清空清单；InkdropshadowHost.kt:150 计入 `clearedCount`；InkdropshadowHost.kt:151 `CLEARED` 标记。
- 判据⑤（shadows 按 cx 稳定排序）：InkdropshadowHost.kt:112 `sortedBy { it.cx }`（TimSort 稳定，同 cx 保持落墨先后）。
- 判据⑥（四态 Ready / Degraded(clamped/displaced) / Empty(无投影) / Failed）：InkdropshadowHost.kt:170-178 `refreshStage`（Failed 优先 → Empty → Degraded → Ready）；InkdropshadowModel.kt:70 `DropshadowStage`。Failed 由非有限浮点输入触发，见 InkdropshadowHost.kt:93-95、137-140。

### 2.2 包 B · 印匣抽屉（sealcase）

公开签名：
- `data class SealSlot(index: Int, sealName: String, sizeMm: Float)`（SealcaseModel.kt:19）
- `data class SealcaseState(slots: List<SealSlot>, opened: Boolean)`（SealcaseModel.kt:31）
- `sealed interface SealcaseEvent`：`DataReady(list)` / `ToggleCase` / `Reset`（SealcaseModel.kt:37）
- `enum class SealcaseMark { PLAIN, FILLED, CLAMPED, DEDUPED, TRIMMED, REJECTED, INVALID }`（SealcaseModel.kt:49）
- `enum class SealcaseStage { Ready, Degraded, Empty, Failed }`（SealcaseModel.kt:70）
- `class SealcaseHost`：`dispatch(event): SealcaseState`；可读 `state / stage / reason / lastMark / stats`（SealcaseHost.kt:56、63、67、71、75）
- `data class SealcaseStats(eventTotal, rejectedCount, invalidCount, filledCount, clampedCount, dedupedCount, trimmedCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（SealcaseStats.kt:12、23、35）

判据编号 ↔ 落点 `文件:行`：
- 判据①（sealName 空白兜底「无名章」计 filled）：SealcaseHost.kt:100 空白判定与回填；SealcaseHost.kt:101-102 名称变更计数；SealcaseHost.kt:121 计入 `filledCount`。
- 判据②（sizeMm 钳到 [8,40] mm，越界计 clamped）：SealcaseHost.kt:104 `coerceIn(8,40)`；SealcaseHost.kt:105 越界判定；SealcaseHost.kt:124 计入 `clampedCount`。
- 判据③（同一 index 重复保留先到者计 deduped）：SealcaseHost.kt:95 同序号比对；SealcaseHost.kt:96 后者跳过并计数；SealcaseHost.kt:127 计入 `dedupedCount`。
- 判据④（slots 超 8 个只保留 sizeMm 最大的 8 个计 trimmed）：SealcaseHost.kt:113 超量计数；SealcaseHost.kt:114 尺寸降序稳定排序后 `take(8)`；SealcaseHost.kt:131 计入 `trimmedCount`。
- 判据⑤（有 slot 才允许 ToggleCase，空匣被拒计 rejected）：SealcaseHost.kt:152 空匣判定；SealcaseHost.kt:153 `reject()`；SealcaseHost.kt:155-157 非空匣翻转开合。
- 判据⑥（四态 Ready / Degraded(filled/clamped/deduped/trimmed) / Empty(无印) / Failed）：SealcaseHost.kt:172-180 `refreshStage`（Failed 优先 → Empty → Degraded → Ready）；SealcaseModel.kt:70 `SealcaseStage`。Failed 由非有限浮点尺寸触发，见 SealcaseHost.kt:90-92。

### 2.3 包 C · 折页阅读（readingfold）

公开签名：
- `data class FoldSpec(folds: Int, linesPerFold: Int)`（ReadingfoldModel.kt:19）
- `data class FoldState(spec: FoldSpec, leftLines: Int, rightLines: Int)`（ReadingfoldModel.kt:31）
- `sealed interface ReadingfoldEvent`：`SetFolds(n)` / `SetLines(total)` / `Flip` / `Reset`（ReadingfoldModel.kt:37）
- `enum class ReadingfoldMark { PLAIN, CLAMPED, REJECTED, FLIPPED, REMAPPED, INVALID }`（ReadingfoldModel.kt:49）
- `enum class ReadingfoldStage { Ready, Degraded, Empty, Failed }`（ReadingfoldModel.kt:70）
- `class ReadingfoldHost`：`dispatch(event): FoldState`；可读 `state / stage / reason / lastMark / stats`（ReadingfoldHost.kt:37、44、48、52、56）
- `data class ReadingfoldStats(eventTotal, rejectedCount, invalidCount, clampedCount, flippedCount, remappedCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ReadingfoldStats.kt:12、23、35）

判据编号 ↔ 落点 `文件:行`：
- 判据①（folds 钳到 [1,4]，越界计 clamped）：ReadingfoldHost.kt:94 越界判定；ReadingfoldHost.kt:95 `coerceIn(1,4)`；ReadingfoldHost.kt:99 计入 `clampedCount`。
- 判据②（linesPerFold = 总行数 / folds 向上取整；总行数 ≤0 两栏均 0 计 rejected）：ReadingfoldHost.kt:113 非正行数拒入；ReadingfoldHost.kt:114 两栏归零；ReadingfoldHost.kt:115 计入 `rejectedCount`；ReadingfoldHost.kt:175 向上取整 `(total + folds - 1) / folds`。
- 判据③（leftLines + rightLines 恒等于采用的行数）：ReadingfoldHost.kt:176 左栏 `(total + 1) / 2`；ReadingfoldHost.kt:177 右栏 `total - leftLines`；和恒为 total。
- 判据④（Flip 交换左右计 flipped）：ReadingfoldHost.kt:143-145 左右栏交换；ReadingfoldHost.kt:146 计入 `flippedCount`；ReadingfoldHost.kt:147 `FLIPPED` 标记。
- 判据⑤（总行数变化按比例重算两栏计 remapped）：ReadingfoldHost.kt:123 与已采用总行数比对；ReadingfoldHost.kt:125 重算；ReadingfoldHost.kt:128 计入 `remappedCount`；ReadingfoldHost.kt:129 `REMAPPED` 标记。
- 判据⑥（四态 Ready / Degraded(clamped/remapped) / Empty(未设总行数) / Failed）：ReadingfoldHost.kt:180-188 `refreshStage`（Failed 优先 → Empty → Degraded → Ready）；ReadingfoldModel.kt:70 `ReadingfoldStage`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'inkdropshadow|sealcase|readingfold'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/inkdropshadow
core/src/main/java/io/legado/app/core/host/readingfold
core/src/main/java/io/legado/app/core/host/sealcase
core/src/test/java/io/legado/app/core/host/inkdropshadow
core/src/test/java/io/legado/app/core/host/readingfold
core/src/test/java/io/legado/app/core/host/sealcase
```
仓内无其他同名目录；`core/host/` 下既有子目录未触碰。

### 3.2 类名层

命令：
```
grep -rnE '(class|data class|enum class|sealed interface|object)\s+(DropShadow|DropshadowState|DropshadowEvent|DropshadowMark|DropshadowStage|InkdropshadowHost|InkdropshadowStats|SealSlot|SealcaseState|SealcaseEvent|SealcaseMark|SealcaseStage|SealcaseHost|SealcaseStats|FoldSpec|FoldState|ReadingfoldEvent|ReadingfoldMark|ReadingfoldStage|ReadingfoldHost|ReadingfoldStats)\b' core/src app/src | grep -vE '/host/(inkdropshadow|sealcase|readingfold)/'
```
输出 4 行，均为**其他包内既有同名简单类型**，全限定名不同、Kotlin 编译不冲突（本三包文件均未 import 它们）：
```
core/src/main/java/io/legado/app/core/compute/CatalogFoldState.kt:82:    data class FoldState(
core/src/main/java/io/legado/app/core/host/tocfold/TocFoldModel.kt:34:data class FoldState(
core/src/main/java/io/legado/app/core/text/layout/folded/FoldSpec.kt:12:data class FoldSpec(
core/src/main/java/io/legado/app/core/text/layout/seal/SealLayout.kt:6:enum class SealSlot {
```
同包内无同名 class/object/enum；跨包同名属仓内既有现象（`FoldState` 在 compute 与 tocfold 已并存两份），接线侧须按全限定名引用，勿裸用简单名。

### 3.3 符号层

命令：
```
grep -rnE '\b(DropShadow|DropshadowState|DropshadowEvent|DropshadowMark|DropshadowStage|InkdropshadowHost|InkdropshadowStats|SealcaseState|SealcaseEvent|SealcaseMark|SealcaseStage|SealcaseHost|SealcaseStats|ReadingfoldEvent|ReadingfoldMark|ReadingfoldStage|ReadingfoldHost|ReadingfoldStats)\b' core/src app/src | grep -vE '/host/(inkdropshadow|sealcase|readingfold)/'
```
输出：0 行（exit 1）。本包新符号在三包目录之外零引用，属新层未接线预期（见 §7）。既有同名 `FoldState / FoldSpec / SealSlot` 已在 §3.2 单列，未计入本层新符号。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(inkdropshadow|sealcase|readingfold)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(inkdropshadow|sealcase|readingfold)'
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
12 件全部 IN-BAND：Model 有效行 29–30、Host 有效行 142–150、Stats 有效行 23–25、Test 有效行 133–142。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`DropshadowState` / `SealcaseState` / `FoldState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：气泡点击墨滴装饰接包 A（按落点与半径画椭圆投影、按浓度衰减），书籍详情印匣抽屉接包 B（按印章清单排布隔层、开合匣盖），对折阅读模式接包 C（按折位与总行数切左右栏、翻折交换）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；三包新符号均无仓内重名引用，接线单不需要按全限定名消歧（跨包简单名同名项见 §3.2）。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无源：包 A 未落墨时落 Empty，浓度初始满值；包 B 未下发印章时落 Empty，ToggleCase 一律被拒；包 C 未设总行数时落 Empty，先翻折也只交换两个零栏。全程不留空白态。
2. 越界与非法输入：包 A 坐标 / 半径双向钳制、非有限浮点进 Failed；包 B 尺寸双向钳制、空白名兜底、同序号去重、超量截断；包 C 折位双向钳制、非正总行数拒入。所有归一不抛异常，快照内不出现 NaN。
3. 时序与幂等：包 A 先落墨后衰减，浓度按当前值递减；同值重复 SetLines 在包 C 记幂等不改 remapped 账；包 B 重复下发清单整体替换，同序号后者让位先到者。
4. 快照回退：三包 `Reset` 均回到初始快照；累计统计不清零，避免复位后观测打点丢失。
5. 时钟边界：本单三包状态迁移不依赖任何墙钟；包 A 的衰减量由 `Fade(delta)` 事件携带，回放测试可构造任意事件序列，Host 内部不读取系统时间。
6. 浮点边界：包 A / 包 B 入参为 NaN / Infinite 时进 Failed 并携带原因；钳制结果一律收口到区间内。包 C 入参全为整数，除法与取整均为 Int 运算，不混 Long / Float。
7. 超量与稳定性：包 A 投影超上限按插入序挤散最早一滴，再按 cx 稳定排序；包 B 截断按尺寸降序、同尺寸保持先到者（稳定排序），不使用返回 Pair 的选取器。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（Inkdropshadow* / Sealcase* / Readingfold*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 clamped / displaced / cleared / rejected，包 B 记 filled / clamped / deduped / trimmed / rejected，包 C 记 clamped / flipped / remapped / rejected；对应支路不设的字段不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线；`reason` 是 Failed 携带的只读说明，不属于事件集合。
- 遗留同名提醒：`FoldState / FoldSpec / SealSlot` 与 `core/compute`、`core/host/tocfold`、`core/text/layout` 内既有类型简单名相同；阅读本三包代码时需看全限定名，避免在接线侧误 import 到 Layout 层版本。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：39 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。
- 契约偏差记录：包 C 的 Failed 态按四态契约声明了逃逸分支，但当前事件集合（Int 折位 / 行数）无可触发的非法输入路径，`fail()` 为后续内部不变量守卫预留；若验收口径要求 Failed 必须由事件直接打穿，需回传调度层裁定是否补一条非法支路。包 A 判据①按字段计数 clamped（一枚投影最多 +3），与单事件计数口径不同；包 B 判据④截断时同尺寸保留先到者，稳定排序未做二次尺寸 tie-break。

## 7. 交接

- 待壳层接线：`InkdropshadowHost` / `SealcaseHost` / `ReadingfoldHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为气泡墨滴装饰域、详情页印匣抽屉域、对折阅读切栏域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块提示：包 A `DropshadowState.shadows` 已按 cx 排序，接线侧画投影时无需再排；包 B `SealcaseState.opened` 仅在匣内有印时翻转，空匣开合状态保持 false；包 C `FoldState.spec.linesPerFold` 为每折行数，左右两栏之和恒等于总行数，翻折不改变总量。

## 8. 回执

域: core/host/{inkdropshadow,sealcase,readingfold}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W430 | 新建 12 | 测试 39 条 | 判废 0 | 对照组 0
