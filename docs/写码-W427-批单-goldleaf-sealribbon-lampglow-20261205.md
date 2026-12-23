# 写码报告 W-427 · 批单一单三包（金箔贴面 / 印绶垂坠 / 烛光晕）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{goldleaf,sealribbon,lampglow}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1465：
  - 包 A `core/src/main/java/io/legado/app/core/host/goldleaf/`：`GoldleafModel.kt`（75）、`GoldleafHost.kt`（221）、`GoldleafStats.kt`（37）；测试 `core/src/test/java/io/legado/app/core/host/goldleaf/GoldleafHostTest.kt`（156，14 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/sealribbon/`：`SealribbonModel.kt`（75）、`SealribbonHost.kt`（201）、`SealribbonStats.kt`（34）；测试 `core/src/test/java/io/legado/app/core/host/sealribbon/SealribbonHostTest.kt`（158，14 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/lampglow/`：`LampglowModel.kt`（75）、`LampglowHost.kt`（239）、`LampglowStats.kt`（37）；测试 `core/src/test/java/io/legado/app/core/host/lampglow/LampglowHostTest.kt`（157，14 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库、`kotlin.math`（`cos` / `abs` / `PI` / `floor` / `min`）与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（三包均不读取墙钟，时长由事件携带）。
- 单文件物理行 ≤239（硬顶 600）；每包 `@Test` 14 条，合计 42 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录、`core/text/layout`、`core/bubble`、`core/chronicle`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 金箔贴面（goldleaf）

公开签名：
- `data class LeafPatch(region: String, loss: Float)`（GoldleafModel.kt:18）
- `data class GoldleafState(patches: List<LeafPatch>, lightAngle: Float, sheen: Float)`（GoldleafModel.kt:30）
- `sealed interface GoldleafEvent`：`DataReady(patches)` / `SetLight(angle)` / `Reset`（GoldleafModel.kt:37）
- `enum class GoldleafMark { PLAIN, INVALID, CLAMPED, WRAPPED, EMPTY, REJECTED }`（GoldleafModel.kt:49）
- `enum class GoldleafStage { Ready, Degraded, Empty, Failed }`（GoldleafModel.kt:70）
- `class GoldleafHost`：`dispatch(event): GoldleafState`；可读 `state / stage / reason / lastMark / stats`（GoldleafHost.kt:85、49、57、61、65、69）
- `data class GoldleafStats(eventTotal, rejectedCount, invalidCount, clampedCount, wrappedCount, emptyCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（GoldleafStats.kt:12、23、35）

判据编号 ↔ 落点 `文件:行`：
- 判据①（region 只允许 标题 / 边框 / 纹章，其他回落 标题计 invalid）：GoldleafHost.kt:42 `REGION_WHITELIST` 白名单；GoldleafHost.kt:45 `FALLBACK_REGION`；GoldleafHost.kt:104 命中白名单放行、否则回落；GoldleafHost.kt:106 非法计数；GoldleafHost.kt:128 计入 `invalidCount`。
- 判据②（loss 钳到 [0,1]，越界计 clamped）：GoldleafHost.kt:108 `coerceIn(LOSS_MIN, LOSS_MAX)`；GoldleafHost.kt:110 越界判定；GoldleafHost.kt:132 计入 `clampedCount`。
- 判据③（lightAngle 归一化到 [0,360)，越界按取模回绕计 wrapped）：GoldleafHost.kt:154 回绕判定；GoldleafHost.kt:155 `((raw % 360) + 360) % 360`；GoldleafHost.kt:160 计入 `wrappedCount`。
- 判据④（sheen = 平均 (1-loss) × |cos(angle)|，结果钳到 [0,1]，角度先转弧度）：GoldleafHost.kt:182 `computeSheen`；GoldleafHost.kt:186 平均存活度；GoldleafHost.kt:187 角度转弧度（`PI / 360`）；GoldleafHost.kt:188 `abs(cos(radians))`；GoldleafHost.kt:189 钳到 [0,1]。
- 判据⑤（patches 为空时 sheen 恒 0 计 empty）：GoldleafHost.kt:119 空清单判定；GoldleafHost.kt:121 光泽归零；GoldleafHost.kt:122 计入 `emptyCount`。
- 判据⑥（四态 Ready / Degraded(invalid/clamped/wrapped) / Empty(无箔片) / Failed）：GoldleafHost.kt:192-200 `refreshStage`（Failed 优先 → Empty → Degraded → Ready）；GoldleafModel.kt:70 `GoldleafStage`。Failed 由非有限浮点输入触发，见 GoldleafHost.kt:102-115、149-151。

### 2.2 包 B · 印绶垂坠（sealribbon）

公开签名：
- `data class RibbonDrop(weightG: Float, hangMs: Long, angleDeg: Float)`（SealribbonModel.kt:19）
- `data class SealribbonState(drop: RibbonDrop, anchored: Boolean)`（SealribbonModel.kt:31）
- `sealed interface SealribbonEvent`：`Hang(weightG)` / `Tick(deltaMs)` / `Unhang` / `Reset`（SealribbonModel.kt:37）
- `enum class SealribbonMark { PLAIN, CLAMPED, REJECTED, NOOP, UNHUNG }`（SealribbonModel.kt:52）
- `enum class SealribbonStage { Ready, Degraded, Empty, Failed }`（SealribbonModel.kt:70）
- `class SealribbonHost`：`dispatch(event): SealribbonState`；可读 `state / stage / reason / lastMark / stats`（SealribbonHost.kt:82、47、54、58、62、66）
- `data class SealribbonStats(eventTotal, rejectedCount, clampedCount, noopCount, unhungCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（SealribbonStats.kt:11、21、32）

判据编号 ↔ 落点 `文件:行`：
- 判据①（weightG 钳到 [5,120] g，越界计 clamped）：SealribbonHost.kt:28/31 上下限；SealribbonHost.kt:100 越界判定；SealribbonHost.kt:101 `coerceIn`；SealribbonHost.kt:106 计入 `clampedCount`。
- 判据②（hangMs 只在 anchored 时累加，deltaMs ≤0 被拒计 rejected）：SealribbonHost.kt:120 悬挂中判定；SealribbonHost.kt:126 `deltaMs <= 0L` 拒入；SealribbonHost.kt:130 `hangMs += deltaMs`。
- 判据③（angleDeg = min(18, weightG/120 × 18 + hangMs/60000 × 2)，钳到 [0,18]）：SealribbonHost.kt:166 `computeAngle`；SealribbonHost.kt:167 重量贡献；SealribbonHost.kt:168 时长贡献；SealribbonHost.kt:170 `min(18, raw).coerceIn(0, 18)`。
- 判据④（Unhang 后 hangMs 归零但 weightG 保留计 unhung）：SealribbonHost.kt:145 `anchored=false`；SealribbonHost.kt:146 `hangMs=0L`；SealribbonHost.kt:147 计入 `unhungCount`；重量字段未重置（SealribbonHost.kt:73）。
- 判据⑤（未悬挂时 Tick noop 计 noop）：SealribbonHost.kt:120 `!anchored` 分支；SealribbonHost.kt:122 计入 `noopCount`；SealribbonHost.kt:123 `NOOP` 标记，状态不改。
- 判据⑥（四态 Ready / Degraded(有 clamped) / Empty(未悬挂) / Failed）：SealribbonHost.kt:173-182 `refreshStage`（Failed 优先 → Empty → Degraded → Ready）；SealribbonModel.kt:70 `SealribbonStage`。Failed 由非有限浮点重量触发，见 SealribbonHost.kt:96-98。

### 2.3 包 C · 烛光晕（lampglow）

公开签名：
- `data class LampSpec(warmth: Float, breath: Float, tempK: Int)`（LampglowModel.kt:19）
- `data class LampState(spec: LampSpec, nightMode: Boolean)`（LampglowModel.kt:31）
- `sealed interface LampglowEvent`：`SetAmbient(level)` / `SetNight(flag)` / `Reset`（LampglowModel.kt:37）
- `enum class LampglowMark { PLAIN, CLAMPED, QUANTIZED, RESET, IDEMPOTENT, REJECTED }`（LampglowModel.kt:49）
- `enum class LampglowStage { Ready, Degraded, Empty, Failed }`（LampglowModel.kt:70）
- `class LampglowHost`：`dispatch(event): LampState`；可读 `state / stage / reason / lastMark / stats`（LampglowHost.kt:106、56、63、67、71、75）
- `data class LampglowStats(eventTotal, rejectedCount, clampedCount, quantizedCount, resetCount, idempotentCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（LampglowStats.kt:12、23、35）

判据编号 ↔ 落点 `文件:行`：
- 判据①（环境亮度 level 钳到 [0,1]，越界计 clamped）：LampglowHost.kt:28/31 上下限；LampglowHost.kt:130 越界判定；LampglowHost.kt:131 `coerceIn`；LampglowHost.kt:138 计入 `clampedCount`。
- 判据②（tempK 由 warmth 线性映射到 [2200,4200]，向下取整到 100 的倍数计 quantized）：LampglowHost.kt:199 线性映射 `TEMP_MIN + warmth × (TEMP_MAX - TEMP_MIN)`；LampglowHost.kt:200 `floor(rawTemp/100) × 100`；LampglowHost.kt:201 量化判定；LampglowHost.kt:142 计入 `quantizedCount`。
- 判据③（breath 在 [0.85,1.0] 之间，按 warmth 反向）：LampglowHost.kt:203 `breath = 1.0 - warmth × 0.15`；LampglowHost.kt:37/40 呼吸上下限常量。
- 判据④（非夜间 breathing 恒 1.0、tempK 回落 6500 计 reset）：LampglowHost.kt:144-146 非夜间 SetAmbient 计入 `resetCount`；LampglowHost.kt:167-170 `SetNight(false)` 计入 `resetCount`；LampglowHost.kt:205-206 白天回落分支。
- 判据⑤（连续相同 ambient 幂等计 idempotent）：LampglowHost.kt:123-124 与上次原始亮度比对；LampglowHost.kt:126 计入 `idempotentCount`；LampglowHost.kt:127 `IDEMPOTENT` 标记，不重算不改状态。
- 判据⑥（四态 Ready / Degraded(clamped/quantized) / Empty(未设环境) / Failed）：LampglowHost.kt:211-219 `refreshStage`（Failed 优先 → Empty → Degraded → Ready）；LampglowModel.kt:70 `LampglowStage`。Failed 由非有限浮点亮度触发，见 LampglowHost.kt:119-121。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'goldleaf|sealribbon|lampglow'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/goldleaf
core/src/main/java/io/legado/app/core/host/lampglow
core/src/main/java/io/legado/app/core/host/sealribbon
core/src/test/java/io/legado/app/core/host/goldleaf
core/src/test/java/io/legado/app/core/host/lampglow
core/src/test/java/io/legado/app/core/host/sealribbon
```
仓内无其他同名目录；`core/host/` 下既有子目录未触碰。

### 3.2 类名层

命令：
```
grep -rnE '(class|data class|enum class|sealed interface|object)\s+(LeafPatch|GoldleafState|GoldleafEvent|GoldleafMark|GoldleafStage|GoldleafHost|GoldleafStats|RibbonDrop|SealribbonState|SealribbonEvent|SealribbonMark|SealribbonStage|SealribbonHost|SealribbonStats|LampSpec|LampState|LampglowEvent|LampglowMark|LampglowStage|LampglowHost|LampglowStats)\b' core/src app/src | grep -vE '/host/(goldleaf|sealribbon|lampglow)/'
```
输出：0 行（exit 1）。三包新声明类型在目录之外无同名 class/object/enum/interface。

### 3.3 符号层

命令：
```
grep -rnE '\b(LeafPatch|GoldleafState|GoldleafEvent|GoldleafMark|GoldleafStage|GoldleafHost|GoldleafStats|RibbonDrop|SealribbonState|SealribbonEvent|SealribbonMark|SealribbonStage|SealribbonHost|SealribbonStats|LampSpec|LampState|LampglowEvent|LampglowMark|LampglowStage|LampglowHost|LampglowStats)\b' core/src app/src | grep -vE '/host/(goldleaf|sealribbon|lampglow)/'
```
输出：0 行（exit 1）。本包新符号在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(goldleaf|sealribbon|lampglow)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(goldleaf|sealribbon|lampglow)'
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
12 件全部 IN-BAND：Model 有效行 29、Host 有效行 141–164、Stats 有效行 21–23、Test 有效行 137–139。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`GoldleafState` / `SealribbonState` / `LampState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：封面烫金装饰接包 A（按光源角度算贴面光泽），印章 / 绶带装饰接包 B（按重量与悬挂时长算垂坠角），夜间阅读色温接包 C（按环境亮度与夜间开关调制烛光）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；三包新符号均无仓内重名，接线单不需要按全限定名消歧。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无源：包 A 未下发箔片时落 Empty，空清单光泽恒 0；包 B 未悬挂时落 Empty，Tick 一律 noop、Unhang 被拒；包 C 未设环境时落 Empty，先切夜间也不产生色温快照。全程不留空白态。
2. 越界与非法输入：包 A 区域名非法回落标题、损耗双向钳制、角度按取模回绕、非有限浮点进 Failed；包 B 重量双向钳制、非正时长拒入；包 C 亮度双向钳制、色温量化到 100 倍数、非有限浮点进 Failed。所有归一不抛异常。
3. 时序与幂等：包 A 先设角度后下清单，角度保留并参与光泽计算；包 B 解绶后重量保留、时长归零，再次 Hang 从零计时；包 C 连续相同 ambient 幂等不改状态，切夜间 / 白天按当前亮度重算，Reset 清掉已设环境。
4. 快照回退：三包 `Reset` 均回到初始快照；累计统计不清零，避免复位后观测打点丢失。
5. 时钟边界：本单三包状态迁移不依赖任何墙钟；包 B 的时长只由 `Tick(deltaMs)` 事件携带，回放测试可构造任意事件序列，Host 内部不读取系统时间。
6. 浮点边界：三包入参为 NaN / Infinite 时进 Failed 并携带原因；光泽、角度、呼吸与色温结果一律 `coerceIn` / 量化收口，快照内不出现 NaN。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（Goldleaf* / Sealribbon* / Lampglow*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 invalid / clamped / wrapped / empty / rejected，包 B 记 clamped / noop / unhung / rejected，包 C 记 clamped / quantized / reset / idempotent / rejected；包 B 无量化支路、包 A 无幂等支路，对应字段不设，不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线；`reason` 是 Failed 携带的只读说明，不属于事件集合。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：42 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。
- 契约偏差记录：包 C 判据②在夜间色温恰好落在 100 倍数上时 `quantizedCount` 不增长（量化判定与原始值相等），钳制 / 量化防御分支已就位并由非整百用例打穿；包 A 判据③角度回绕在 `[0,360)` 内不触发回绕计数，边界 360° 按 wrapped 处理。若验收口径要求两条支路必须由事件直接打穿，需回传调度层裁定。

## 7. 交接

- 待壳层接线：`GoldleafHost` / `SealribbonHost` / `LampglowHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为封面烫金装饰域、印章绶带装饰域、夜间阅读色温域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块提示：包 A `GoldleafState.patches` 与 `lightAngle` 同快照，接线侧画光泽时应按当前角度重算；包 B `RibbonDrop.hangMs` 仅在 `anchored=true` 时增长，解绶后读重量即可；包 C `LampSpec.tempK` 在白天恒为 6500，接线侧勿把白天值误当夜间色温。

## 8. 回执

域: core/host/{goldleaf,sealribbon,lampglow}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W427 | 新建 12 | 测试 42 条 | 判废 0 | 对照组 0
