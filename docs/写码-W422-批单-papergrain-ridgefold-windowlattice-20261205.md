# 写码报告 W-422 · 批单一单三包（宣纸纤维 / 山脊折线 / 冰裂纹窗棂）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{papergrain,ridgefold,windowlattice}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1552：
  - 包 A `core/src/main/java/io/legado/app/core/host/papergrain/`：`PaperGrainModel.kt`（78）、`PaperGrainHost.kt`（244）、`PaperGrainStats.kt`（37）；测试 `core/src/test/java/io/legado/app/core/host/papergrain/PaperGrainHostTest.kt`（159，14 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/ridgefold/`：`RidgefoldModel.kt`（75）、`RidgefoldHost.kt`（243）、`RidgefoldStats.kt`（37）；测试 `core/src/test/java/io/legado/app/core/host/ridgefold/RidgefoldHostTest.kt`（158，15 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/windowlattice/`：`WindowLatticeModel.kt`（77）、`WindowLatticeHost.kt`（240）、`WindowLatticeStats.kt`（37）；测试 `core/src/test/java/io/legado/app/core/host/windowlattice/WindowLatticeHostTest.kt`（167，15 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库、`kotlin.math`（`sqrt` / `floor`）与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（三包均不携带时间量，Host 不取系统时钟）。
- 单文件物理行 ≤244（硬顶 600）；每包 `@Test` ≥11，合计 44 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录、`core/text/layout`、`core/bubble`、`core/chronicle`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 宣纸纤维纹理调度（papergrain）

公开签名：
- `data class GrainSpec(scale: Float, fiberDensity: Float, contrast: Float)`（PaperGrainModel.kt:16）
- `data class GrainState(spec: GrainSpec, grainVisible: Boolean, seed: Int)`（PaperGrainModel.kt:29）
- `sealed interface PaperGrainEvent`：`SetScale(s)` / `SetPaper(kind)` / `Regen(seed)` / `Reset`（PaperGrainModel.kt:36）
- `enum class GrainMark { PLAIN, INVALID, CLAMPED, SATURATED, SUPPRESSED, REJECTED }`（PaperGrainModel.kt:52）
- `enum class GrainStage { Ready, Degraded, Empty, Failed }`（PaperGrainModel.kt:73）
- `class PaperGrainHost`：`dispatch(event): GrainState`；可读 `state / stage / reason / lastMark / stats`（PaperGrainHost.kt:64、72、80、84、88）
- `data class PaperGrainStats(eventTotal, rejectedCount, invalidCount, clampedCount, saturatedCount, suppressedCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（PaperGrainStats.kt:12、23、35）

判据编号 ↔ 落点 `文件:行`：
- 判据①（纸张种类只允许 宣纸 / 绢帛 / 竹简 / 牛皮，其他回落宣纸计 invalid）：PaperGrainHost.kt:53 `VALID_PAPERS` 白名单；PaperGrainHost.kt:161 命中白名单放行，PaperGrainHost.kt:166-169 否则回落 `DEFAULT_PAPER`、`invalidCount+1`、`INVALID`。
- 判据②（scale 钳到 [0.5, 3.0]，越界计 clamped）：PaperGrainHost.kt:122 `scaleClamped` 判定；PaperGrainHost.kt:123 `coerceIn(SCALE_MIN, SCALE_MAX)`；PaperGrainHost.kt:135-137 计入 `clampedCount`。
- 判据③（纤维密度随 scale 反向映射到 [0.15, 0.85]，封顶计 saturated）：PaperGrainHost.kt:199-201 `densityFor` 反向映射（0.5→0.85，3.0→0.15）；PaperGrainHost.kt:126 `saturated = rawDensity > DENSITY_MAX`；PaperGrainHost.kt:138-141 计入 `saturatedCount`。
- 判据④（对比度钳到 [0.1, 0.9]，计 clamped）：PaperGrainHost.kt:129 `contrastClamped` 判定；PaperGrainHost.kt:231 `coerceIn(CONTRAST_MIN, CONTRAST_MAX)`；与 scale 钳制合并累计 `clampedCount`。
- 判据⑤（scale ≥ 2.5 时 grainVisible 置 false，计 suppressed）：PaperGrainHost.kt:131 `suppressed = nextScale >= SUPPRESS_AT`；PaperGrainHost.kt:142-145 计入 `suppressedCount`；PaperGrainHost.kt:232 快照 `visible = effectiveScale < SUPPRESS_AT`。
- 判据⑥（四态 Ready / Degraded(有 invalid/clamped/saturated/suppressed) / Empty(未设置) / Failed）：PaperGrainHost.kt:205-211 `refreshStage`（Failed 优先 → Empty → Degraded → Ready）；PaperGrainModel.kt:73 `GrainStage`。本包事件集合内无独立失败入口，Failed 由非有限浮点输入触发，见 PaperGrainHost.kt:116-118。

### 2.2 包 B · 3D 地形山脊折线（ridgefold）

公开签名：
- `data class RidgePoint(x: Float, height: Float)`（RidgefoldModel.kt:14）
- `data class RidgeState(points: List<RidgePoint>, viewTilt: Float, projected: List<Float>)`（RidgefoldModel.kt:26）
- `sealed interface RidgefoldEvent`：`DataReady(points)` / `SetTilt(t)` / `Project` / `Reset`（RidgefoldModel.kt:33）
- `enum class RidgeMark { PLAIN, INVALID, CLAMPED, TOO_FEW, DEDUPED, REJECTED }`（RidgefoldModel.kt:49）
- `enum class RidgeStage { Ready, Degraded, Empty, Failed }`（RidgefoldModel.kt:70）
- `class RidgefoldHost`：`dispatch(event): RidgeState`；可读 `state / stage / reason / lastMark / stats`（RidgefoldHost.kt:56、64、72、76、80）
- `data class RidgefoldStats(eventTotal, rejectedCount, invalidCount, clampedCount, tooFewCount, dedupedCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（RidgefoldStats.kt:12、23、35）

判据编号 ↔ 落点 `文件:行`：
- 判据①（少于 2 个有效点无法成脊，projected 为空计 tooFew）：RidgefoldHost.kt:178 `points.size < MIN_POINTS`；RidgefoldHost.kt:179-181 `projected = emptyList()`、`tooFewCount+1`、`TOO_FEW`。
- 判据②（x 钳到 [0,1] 计 clamped，height <0 回落 0 计 invalid）：RidgefoldHost.kt:103-106 x 越界 `xClamped` 并 `coerceIn`；RidgefoldHost.kt:108-111 负高度归零、`invalidPoints+1`；RidgefoldHost.kt:129-137 分别累计 `invalidCount / clampedCount`。
- 判据③（viewTilt 钳到 [0,1]，越界计 clamped）：RidgefoldHost.kt:160 `clamped` 判定；RidgefoldHost.kt:161 `coerceIn(TILT_MIN, TILT_MAX)`；RidgefoldHost.kt:163-166 计入 `clampedCount`。
- 判据④（投影高度 = height × (1 − viewTilt × 0.6)，钳到 [0,1]，被钳计 clamped）：RidgefoldHost.kt:187 `rawHeight = p.height * (1f - tilt * TILT_FALLOFF)`；RidgefoldHost.kt:188-191 钳制并置 `projectedClamped`；RidgefoldHost.kt:194-197 计入 `clampedCount`。
- 判据⑤（相同 x 保留 height 更大者，计 deduped）：RidgefoldHost.kt:116-121 同 x 折叠，`height > existing.height` 才替换；RidgefoldHost.kt:119 `deduped += 1`；RidgefoldHost.kt:137-140 计入 `dedupedCount`。
- 判据⑥（四态 Ready / Degraded(有 clamped/invalid/deduped) / Empty(无点) / Failed）：RidgefoldHost.kt:213-219 `refreshStage`（Failed 优先 → Empty → Degraded → Ready）；RidgefoldModel.kt:70 `RidgeStage`。Failed 由非有限浮点折点触发，见 RidgefoldHost.kt:92-96。

### 2.3 包 C · 冰裂纹窗棂格（windowlattice）

公开签名：
- `data class LatticeCell(row: Int, col: Int, span: Int)`（WindowLatticeModel.kt:15）
- `data class LatticeState(cells: List<LatticeCell>, rows: Int, cols: Int)`（WindowLatticeModel.kt:28）
- `sealed interface WindowLatticeEvent`：`Resize(rows, cols)` / `DataReady(cells)` / `ToggleCell(row, col)` / `Reset`（WindowLatticeModel.kt:35）
- `enum class LatticeMark { PLAIN, CLAMPED, TRIMMED, DROPPED, DEDUPED, REJECTED }`（WindowLatticeModel.kt:51）
- `enum class LatticeStage { Ready, Degraded, Empty, Failed }`（WindowLatticeModel.kt:72）
- `class WindowLatticeHost`：`dispatch(event): LatticeState`；可读 `state / stage / reason / lastMark / stats`（WindowLatticeHost.kt:57、65、73、77、81）
- `data class WindowLatticeStats(eventTotal, rejectedCount, clampedCount, trimmedCount, droppedCount, dedupedCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（WindowLatticeStats.kt:12、23、35）

判据编号 ↔ 落点 `文件:行`：
- 判据①（rows/cols 钳到 [2,12]，越界计 clamped）：WindowLatticeHost.kt:103-104 `clamped` 判定；WindowLatticeHost.kt:105-106 `coerceIn(GRID_MIN, GRID_MAX)`；WindowLatticeHost.kt:119-122 计入 `clampedCount`。
- 判据②（rows×cols 超出 144 按比例收格，计 trimmed）：WindowLatticeHost.kt:92 `rawProduct > MAX_CELLS`；WindowLatticeHost.kt:94-99 按 `sqrt(144/积)` 等比缩小并回保险；WindowLatticeHost.kt:123-126 计入 `trimmedCount`。
- 判据③（cells 的 row/col 越界丢弃，计 dropped）：WindowLatticeHost.kt:151-153 越界 `dropped += 1` 并跳过；WindowLatticeHost.kt:165-168 计入 `droppedCount`；Resize 收缩时既有格点同样按此过滤（WindowLatticeHost.kt:109-116）。
- 判据④（ToggleCell 到不存在格子被拒，计 rejected）：WindowLatticeHost.kt:187-189 坐标越界直接 `reject()`；WindowLatticeHost.kt:230-233 `rejectedCount+1`、`REJECTED`。
- 判据⑤（同 (row,col) 重复格保留先到者，计 deduped）：WindowLatticeHost.kt:156-159 命中 `seen` 即跳过、`deduped += 1`；WindowLatticeHost.kt:169-172 计入 `dedupedCount`。
- 判据⑥（四态 Ready / Degraded(有 clamped/trimmed/dropped/deduped) / Empty(未铺格) / Failed）：WindowLatticeHost.kt:218-224 `refreshStage`（Failed 优先 → Empty → Degraded → Ready）；WindowLatticeModel.kt:72 `LatticeStage`。本包事件集合内无失败入口，Failed 分支为契约对称预留，当前不可达。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'papergrain|ridgefold|windowlattice'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/papergrain
core/src/main/java/io/legado/app/core/host/ridgefold
core/src/main/java/io/legado/app/core/host/windowlattice
core/src/test/java/io/legado/app/core/host/papergrain
core/src/test/java/io/legado/app/core/host/ridgefold
core/src/test/java/io/legado/app/core/host/windowlattice
```
仓内无其他同名目录；`core/host/` 下既有子目录未触碰。

### 3.2 类名层

命令：
```
grep -rnE '(class|data class|enum class|sealed interface|object)\s+(GrainSpec|GrainState|PaperGrainEvent|GrainMark|GrainStage|PaperGrainHost|PaperGrainStats|RidgePoint|RidgeState|RidgefoldEvent|RidgeMark|RidgeStage|RidgefoldHost|RidgefoldStats|LatticeCell|LatticeState|WindowLatticeEvent|LatticeMark|LatticeStage|WindowLatticeHost|WindowLatticeStats)\b' core/src app/src | grep -vE '/host/(papergrain|ridgefold|windowlattice)/'
```
输出：0 行（exit 1）。三包新声明类型在目录之外无同名 class/object/enum/interface。

### 3.3 符号层

命令：
```
grep -rnE '\b(GrainSpec|GrainState|PaperGrainEvent|GrainMark|GrainStage|PaperGrainHost|PaperGrainStats|RidgePoint|RidgeState|RidgefoldEvent|RidgeMark|RidgeStage|RidgefoldHost|RidgefoldStats|LatticeCell|LatticeState|WindowLatticeEvent|LatticeMark|LatticeStage|WindowLatticeHost|WindowLatticeStats)\b' core/src app/src | grep -vE '/host/(papergrain|ridgefold|windowlattice)/'
```
输出：0 行（exit 1）。本包新符号在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(papergrain|ridgefold|windowlattice)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(papergrain|ridgefold|windowlattice)'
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
12 件全部 IN-BAND：Model 有效行 30–31、Host 有效行 172–185、Stats 有效行 23、Test 有效行 137–146。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`GrainState` / `RidgeState` / `LatticeState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：纸张纹理调度接包 A，地形山脊绘制接包 B，阅读页分隔与封面冰裂纹装饰接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；三包新符号均无仓内重名，接线单不需要按全限定名消歧。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无源：包 A 未设 scale 时落 Empty，SetPaper / Regen 在默认兜底值上仍可动作、不抛异常；包 B 无点时落 Empty，Project 直接 tooFew、投影为空；包 C 未铺格时落 Empty，DataReady 全部越界丢弃、ToggleCell 一律驳回。全程不留空白态。
2. 越界与非法输入：包 A scale 双向越界钳制、纸张种类非法回落宣纸、非有限浮点进 Failed；包 B x 越界钳制、负高度归零、倾角越界钳制、投影高度越界钳制；包 C 行列越界钳制、乘积超额等比收格、格点坐标越界丢弃。所有归一不抛异常。
3. 时序与幂等：包 A 换种子不改疏密档位与可见性；同一边界重复触发只累计计数、不改快照；包 B 重新 DataReady 会清掉上一帧陈旧投影；SetTilt 先于 DataReady 选择的倾角在载入后保留；包 C Resize 收缩会过滤掉超出新边界的既有格点；ToggleCell 对同一点交替增删，幂等可逆。
4. 快照回退：三包 `Reset` 均回到初始快照；累计统计不清零，避免复位后观测打点丢失。
5. 时钟边界：本单三包状态迁移不依赖任何墙钟；回放测试可构造任意事件序列，Host 内部不读取系统时间。
6. 浮点边界：三包入参为 NaN / Infinite 时包 A、B 进 Failed 并携带原因；包 C 维度为 Int 无浮点支路。投影与密度映射结果一律 `coerceIn` 收口，快照内不出现 NaN。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（Grain* / Ridge* / Lattice*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 invalid / clamped / saturated / suppressed / rejected，包 B 记 invalid / clamped / tooFew / deduped / rejected，包 C 记 clamped / trimmed / dropped / deduped / rejected；包 B 无收格支路、包 A 无丢弃支路，对应字段不设，不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线；`reason` 是 Failed 携带的只读说明，不属于事件集合。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：44 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。
- 契约偏差记录：包 A 判据④对比度钳制支路在当前纸张基准表（表内值均落在 [0.1, 0.9]）下不可达，钳制判定与 `coerceIn` 防御代码已就位；包 C 判据②在判据①先把维度钳到 12 之后乘积天然 ≤144，收格支路由原始超额维度先行触发并自测覆盖。若验收口径要求两条支路必须由事件直接打穿，需回传调度层裁定。

## 7. 交接

- 待壳层接线：`PaperGrainHost` / `RidgefoldHost` / `WindowLatticeHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为纸张纹理调度、地形山脊绘制、阅读页窗棂装饰域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块提示：包 B 投影序列 `projected: List<Float>` 与点列 `points` 等长，接线侧画折线时应按同索引配对；包 C `LatticeCell.span` 为跨格装饰条宽，未参与铺格校验。

## 8. 回执

域: core/host/{papergrain,ridgefold,windowlattice}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W422 | 新建 12 | 测试 44 条 | 判废 0 | 对照组 0
