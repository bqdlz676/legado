# 写码报告 W-426 · 批单一单三包（稿纸格 / 书挡阴影 / 目录浮层）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{inkgridpaper,bookendshade,tocfloat}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1317：
  - 包 A `core/src/main/java/io/legado/app/core/host/inkgridpaper/`：`InkgridpaperModel.kt`（69）、`InkgridpaperHost.kt`（198）、`InkgridpaperStats.kt`（33）；测试 `core/src/test/java/io/legado/app/core/host/inkgridpaper/InkgridpaperHostTest.kt`（150，14 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/bookendshade/`：`BookendshadeModel.kt`（61）、`BookendshadeHost.kt`（171）、`BookendshadeStats.kt`（33）；测试 `core/src/test/java/io/legado/app/core/host/bookendshade/BookendshadeHostTest.kt`（133，13 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/tocfloat/`：`TocfloatModel.kt`（71）、`TocfloatHost.kt`（203）、`TocfloatStats.kt`（35）；测试 `core/src/test/java/io/legado/app/core/host/tocfloat/TocfloatHostTest.kt`（160，15 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库与 `org.junit`（本单三包未使用 `kotlin.math`）；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（三包均不携带时间量，Host 不取系统时钟）。
- 单文件物理行 ≤203（硬顶 600）；每包 `@Test` ≥11，合计 42 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录、`core/text/layout`、`core/bubble`、`core/chronicle`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 稿纸格底纹（inkgridpaper）

公开签名：
- `data class GridSpec(rows: Int, cols: Int, linePx: Float)`（InkgridpaperModel.kt:16）
- `data class GridState(spec: GridSpec, visible: Boolean)`（InkgridpaperModel.kt:29）
- `sealed interface InkgridpaperEvent`：`Resize(rows, cols)` / `SetLineWidth(w)` / `SetVisible(flag)` / `Reset`（InkgridpaperModel.kt:36）
- `enum class GridMark { PLAIN, CLAMPED, SUPPRESSED, REJECTED }`（InkgridpaperModel.kt:51）
- `enum class GridStage { Ready, Degraded, Empty, Failed }`（InkgridpaperModel.kt:69）
- `class InkgridpaperHost`：`dispatch(event): GridState`；可读 `state / stage / reason / lastMark / stats`（InkgridpaperHost.kt:45、49、53、57、61）
- `data class InkgridpaperStats(eventTotal, rejectedCount, clampedCount, suppressedCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（InkgridpaperStats.kt:12、23、35）

判据编号 ↔ 落点 `文件:行`：
- 判据①（rows/cols 钳到 [1, 60]，越界计 clamped）：InkgridpaperHost.kt:95-96 双向越界判定；InkgridpaperHost.kt:97-98 `coerceIn(GRID_MIN, GRID_MAX)`；InkgridpaperHost.kt:110-111 计入 `clampedCount`。
- 判据②（linePx 钳到 [0.5, 2.0]，越界计 clamped）：InkgridpaperHost.kt:134 越界判定；InkgridpaperHost.kt:135 `coerceIn(LINE_MIN, LINE_MAX)`；InkgridpaperHost.kt:136-138 计入 `clampedCount`。
- 判据③（rows×cols > 1200 自动置 visible=false，计 suppressed）：InkgridpaperHost.kt:103 密度判定；InkgridpaperHost.kt:105-107 置降级并计入 `suppressedCount`；快照侧 InkgridpaperHost.kt:190-191 叠加 `!dense` 再出 `visible`。
- 判据④（行列都不小于 1 且有 linePx 才算可用）：未设尺寸落 Empty，InkgridpaperHost.kt:172-177 `refreshStage` 首支 `rows == 0 -> Empty`；首次铺格未设线宽时回落默认线宽 InkgridpaperHost.kt:99-101。
- 判据⑤（显式 `SetVisible(true)` 若无尺寸则被拒，计 rejected）：InkgridpaperHost.kt:148-151 无尺寸且置 true 直接 `reject()`；InkgridpaperHost.kt:183-186 `rejectedCount+1`、`REJECTED`。
- 判据⑥（四态 Ready / Degraded(有 clamped/suppressed) / Empty(未设尺寸) / Failed）：InkgridpaperHost.kt:172-177 `refreshStage`（Failed 优先 → Empty → Degraded → Ready）；InkgridpaperModel.kt:69 `GridStage`。Failed 由非有限浮点线宽触发，见 InkgridpaperHost.kt:127-131。

### 2.2 包 B · 书挡端侧阴影（bookendshade）

公开签名：
- `data class ShadeSpec(index: Int, intensity: Float)`（BookendshadeModel.kt:14）
- `data class ShadeState(shades: List<ShadeSpec>, totalBooks: Int)`（BookendshadeModel.kt:26）
- `sealed interface BookendshadeEvent`：`DataReady(count)` / `Reset`（BookendshadeModel.kt:33）
- `enum class ShadeMark { PLAIN, CLAMPED, LIMITED, REJECTED }`（BookendshadeModel.kt:45）
- `enum class ShadeStage { Ready, Degraded, Empty, Failed }`（BookendshadeModel.kt:57）
- `class BookendshadeHost`：`dispatch(event): ShadeState`；可读 `state / stage / reason / lastMark / stats`（BookendshadeHost.kt:39、43、47、51、55）
- `data class BookendshadeStats(eventTotal, rejectedCount, clampedCount, limitedCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（BookendshadeStats.kt:12、23、35）

判据编号 ↔ 落点 `文件:行`：
- 判据①（count ≤ 0 不放阴影，计 rejected）：BookendshadeHost.kt:80-85 清空序列、`REJECTED`、`rejectedCount+1`。
- 判据②（强度 0.35 封顶，按到端点距离线性衰减，距离 ≥3 本为 0）：BookendshadeHost.kt:106 取到近端距离；BookendshadeHost.kt:107-111 `distance >= REACH` 归 0，否则 `MAX_INTENSITY * (1 - distance/3)`。
- 判据③（结果钳到 [0, 0.35]，计 clamped）：BookendshadeHost.kt:112 `coerceIn(0f, MAX_INTENSITY)`；BookendshadeHost.kt:113-115 越界累加 `clamped`；BookendshadeHost.kt:126-128 计入 `clampedCount`。
- 判据④（shades 按 index 升序稳定排序）：BookendshadeHost.kt:120 `built.sortedBy { it.index }`。
- 判据⑤（count 超过 40 只给端点各 3 本放阴影，计 limited）：BookendshadeHost.kt:90 `count > LIMITED_BOOKS`；BookendshadeHost.kt:92-96 仅收端点三对序号；BookendshadeHost.kt:122-124 计入 `limitedCount`。
- 判据⑥（四态 Ready / Degraded(有 clamped/limited) / Empty(无书) / Failed）：BookendshadeHost.kt:150-156 `refreshStage`（Failed 优先 → Empty → Degraded → Ready）；BookendshadeModel.kt:57 `ShadeStage`。本包事件集合内无独立失败入口，Failed 分支为契约对称预留，当前不可达。

### 2.3 包 C · 目录浮层（tocfloat）

公开签名：
- `data class FloatEntry(index: Int, title: String, anchored: Boolean)`（TocfloatModel.kt:14）
- `data class FloatState(entries: List<FloatEntry>, currentIndex: Int, centeredIndex: Int)`（TocfloatModel.kt:26）
- `sealed interface TocfloatEvent`：`DataReady(list)` / `Jump(index)` / `Reset`（TocfloatModel.kt:33）
- `enum class FloatMark { PLAIN, DEDUPED, FILLED, TRIMMED, REJECTED }`（TocfloatModel.kt:48）
- `enum class FloatStage { Ready, Degraded, Empty, Failed }`（TocfloatModel.kt:60）
- `class TocfloatHost`：`dispatch(event): FloatState`；可读 `state / stage / reason / lastMark / stats`（TocfloatHost.kt:34、38、42、46、50）
- `data class TocfloatStats(eventTotal, rejectedCount, dedupedCount, filledCount, trimmedCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（TocfloatStats.kt:12、23、35）

判据编号 ↔ 落点 `文件:行`：
- 判据①（entries 按 index 升序稳定排序，重复 index 保留先到者，计 deduped）：TocfloatHost.kt:91-95 按到达顺序去重、命中 `seen` 即跳过；TocfloatHost.kt:116 `sortedBy { it.index }`；TocfloatHost.kt:133-135 计入 `dedupedCount`。
- 判据②（Jump 越界被拒，计 rejected）：TocfloatHost.kt:158-161 空序列或不存在该 index 直接 `reject()`；TocfloatHost.kt:193-196 `rejectedCount+1`、`REJECTED`。
- 判据③（centeredIndex 恒跟随 currentIndex）：TocfloatHost.kt:120 载入后同源赋值；TocfloatHost.kt:163-164 跳转后同源赋值；快照侧 TocfloatHost.kt:200 同出。
- 判据④（title 空白用「第 N 章」兜底，N = index+1，计 filled）：TocfloatHost.kt:104 `isBlank()` 判定；TocfloatHost.kt:105-110 兜底文案 `"第 ${entry.index + 1} 章"`；TocfloatHost.kt:111-113 计入 `filledCount`。
- 判据⑤（entries 超过 200 条只保留当前章前后各 100 条，计 trimmed）：TocfloatHost.kt:124 超额判定；TocfloatHost.kt:125-129 按当前位置 ±100 截窗；TocfloatHost.kt:141-143 计入 `trimmedCount`。
- 判据⑥（四态 Ready / Degraded(有 deduped/filled/trimmed) / Empty(无条目) / Failed）：TocfloatHost.kt:182-188 `refreshStage`（Failed 优先 → Empty → Degraded → Ready）；TocfloatModel.kt:60 `FloatStage`。本包事件集合内无独立失败入口，Failed 分支为契约对称预留，当前不可达。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'inkgridpaper|bookendshade|tocfloat'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/bookendshade
core/src/main/java/io/legado/app/core/host/inkgridpaper
core/src/main/java/io/legado/app/core/host/tocfloat
core/src/test/java/io/legado/app/core/host/bookendshade
core/src/test/java/io/legado/app/core/host/inkgridpaper
core/src/test/java/io/legado/app/core/host/tocfloat
```
仓内无其他同名目录；`core/host/` 下既有子目录未触碰。

### 3.2 类名层

命令：
```
grep -rnE '(class|data class|enum class|sealed interface|object)\s+(GridSpec|GridState|InkgridpaperEvent|GridMark|GridStage|InkgridpaperHost|InkgridpaperStats|ShadeSpec|ShadeState|BookendshadeEvent|ShadeMark|ShadeStage|BookendshadeHost|BookendshadeStats|FloatEntry|FloatState|TocfloatEvent|FloatMark|FloatStage|TocfloatHost|TocfloatStats)\b' core/src app/src | grep -vE '/host/(inkgridpaper|bookendshade|tocfloat)/'
```
输出（4 行，均为仓内既有、不同包的同名类型，本单未读未改）：
```
core/src/main/java/io/legado/app/core/host/bookcardgrid/BookCardGridModel.kt:33:data class GridState(
core/src/main/java/io/legado/app/core/host/bookcardgrid/BookCardGridModel.kt:59:enum class GridMark {
core/src/main/java/io/legado/app/core/host/bookcardgrid/BookCardGridModel.kt:89:enum class GridStage {
core/src/main/java/io/legado/app/core/text/layout/ruling/GridSpec.kt:10:class GridSpec(
```
裁定：以上分别属包 `io.legado.app.core.host.bookcardgrid` 与避让目录 `io.legado.app.core.text.layout.ruling`，与本单三包包名不同；Kotlin 跨包同名合法，不构成同包重名。本单契约名 `GridSpec / GridState` 为派单 Model 命名所指定，未改名避让。本包新声明类型（Inkgridpaper* / Bookendshade* / Tocfloat* / ShadeSpec / ShadeState / FloatEntry / FloatState）在目录之外无同名 class/object/enum/interface。

### 3.3 符号层

命令：
```
grep -rnE '\b(GridSpec|GridState|InkgridpaperEvent|GridMark|GridStage|InkgridpaperHost|InkgridpaperStats|ShadeSpec|ShadeState|BookendshadeEvent|ShadeMark|ShadeStage|BookendshadeHost|BookendshadeStats|FloatEntry|FloatState|TocfloatEvent|FloatMark|FloatStage|TocfloatHost|TocfloatStats)\b' core/src app/src | grep -vE '/host/(inkgridpaper|bookendshade|tocfloat)/'
```
输出：除 §3.2 已列 bookcardgrid / ruling 既有同名类型的自引用外，本单新符号在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(inkgridpaper|bookendshade|tocfloat)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(inkgridpaper|bookendshade|tocfloat)'
```
输出：0 行（exit 1）。`origin/green` 引用存在（17679 个在册文件），本单三包 host 路径在远支中不存在。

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
12 件全部 IN-BAND：Model 有效行 25–29、Host 有效行 123–153、Stats 有效行 19–21、Test 有效行 114–139。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`GridState` / `ShadeState` / `FloatState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：写作 / 笔记页方格底纹接包 A，书架端侧暗角装饰接包 B，长按呼出的浮动目录接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；三包新符号均无仓内重名（§3.2 既有同名类型在不同包），接线单不需要按全限定名消歧。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无源：包 A 未设尺寸落 Empty，`SetVisible(false)` 在空态仍可动作不抛异常；包 B count ≤ 0 清空序列落 Empty，`Reset` 不依赖书本存在；包 C 空列表 `DataReady` 保持 Empty，`Jump` 在空序列一律驳回。全程不留空白态。
2. 越界与非法输入：包 A 行列双向越界钳制、线宽双向越界钳制、非有限浮点进 Failed；包 B count 非正驳回、强度公式结果防御性钳到 [0, 0.35]；包 C 重复序号保先、空白标题兜底、超 200 截窗。所有归一不抛异常。
3. 时序与幂等：包 A 过密压制后改回稀疏尺寸自动恢复可见；同一边界重复触发只累计计数、不改快照；包 B 重新 `DataReady` 清掉上一帧陈旧阴影；包 C 重新载入保留当前章（若新列表仍含该序号），否则回落首条；`Jump` 对同一序号重复跳转幂等。
4. 快照回退：三包 `Reset` 均回到初始快照；累计统计不清零，避免复位后观测打点丢失。
5. 时钟边界：本单三包状态迁移不依赖任何墙钟；回放测试可构造任意事件序列，Host 内部不读取系统时间。
6. 整数与浮点边界：包 A 行列积为 Int（上限 60×60=3600）无溢出；包 B 衰减强度先算 `distance.toFloat() / REACH.toFloat()`，避免 Int/Float 混算；包 C 序号窗口两端 `coerceAtLeast(0)` / `coerceAtMost(last)` 防越界。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（Grid* / Shade* / Float*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 clamped / suppressed / rejected，包 B 记 clamped / limited / rejected，包 C 记 deduped / filled / trimmed / rejected；包 A 无去重支路、包 B 无填充支路、包 C 无钳制支路，对应字段不设，不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线；`reason` 是 Failed 携带的只读说明，不属于事件集合。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：42 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。
- 契约偏差记录：包 B 判据③钳制支路在当前衰减公式（原始值天然落在 [0, 0.35]）下不可达，钳制判定与 `coerceIn` 防御代码已就位；包 B、包 C 的 Failed 分支无事件入口，按契约四态对称预留。若验收口径要求这两条支路必须由事件直接打穿，需回传调度层裁定。

## 7. 交接

- 待壳层接线：`InkgridpaperHost` / `BookendshadeHost` / `TocfloatHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为写作笔记页方格底纹、书架端侧暗角、浮动目录域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块提示：包 B 阴影条目 `index` 与 `intensity` 按同条目配对，接线侧画暗角时按 index 落位；包 C `FloatEntry.anchored` 为锚定标记原样保留，未参与去重与排序；包 A `GridSpec.linePx` 在首次 `Resize` 未设线宽时回落 1.0px，后续 `SetLineWidth` 覆盖。

## 8. 回执

域: core/host/{inkgridpaper,bookendshade,tocfloat}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W426 | 新建 12 | 测试 42 条 | 判废 0 | 对照组 0
