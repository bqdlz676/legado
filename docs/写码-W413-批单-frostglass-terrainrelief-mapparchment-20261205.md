# 写码报告 W-413 · 批单一单三包（磨砂毛玻璃 / 地形隆起 / 绢帛羊皮纸地图）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{frostglass,terrainrelief,mapparchment}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1746：
  - 包 A `core/src/main/java/io/legado/app/core/host/frostglass/`：`FrostGlassModel.kt`（96）、`FrostGlassHost.kt`（286）、`FrostGlassStats.kt`（43）；测试 `core/src/test/java/io/legado/app/core/host/frostglass/FrostGlassHostTest.kt`（213，15 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/terrainrelief/`：`TerrainReliefModel.kt`（85）、`TerrainReliefHost.kt`（280）、`TerrainReliefStats.kt`（40）；测试 `core/src/test/java/io/legado/app/core/host/terrainrelief/TerrainReliefHostTest.kt`（170，15 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/mapparchment/`：`MapParchmentModel.kt`（89）、`MapParchmentHost.kt`（239）、`MapParchmentStats.kt`（38）；测试 `core/src/test/java/io/legado/app/core/host/mapparchment/MapParchmentHostTest.kt`（167，14 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库、`kotlin.math`（`ceil`）与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟（Host 不取 `currentTimeMillis` / `nanoTime`，时间由事件携带）。
- 单文件物理行 ≤286（硬顶 600）；每包 `@Test` ≥11，合计 44 条；无 `@Ignore`、无占位断言，断言均为具体值（改坏行为即变红）。
- 本单未碰工作区其他未提交改动；未读未改 `core/host/` 其他子目录（含 silktexture / inkparticle / gildedglow）、`core/a2/`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*`。

## 2. 三包契约

### 2.1 包 A · 磨砂毛玻璃状态机

公开签名：
- `enum GlassMode { NONE, LIGHT, MEDIUM, HEAVY }`（Model.kt:13）
- `data class GlassSpec(blurRadiusDp, tintAlpha, saturate, borderAlpha: Float)`（Model.kt:28）
- `data class GlassState(mode, spec, supported: Boolean)`（Model.kt:42）
- `sealed interface FrostGlassEvent`：`SetMode(m)` / `SetSpec(spec)` / `SetSupported(on)` / `Reset`（Model.kt:49-61）
- `enum FrostGlassMark { PLAIN, REJECTED, INVALID, OVERRIDDEN, FALLBACK, CLAMPED, AUTODOWN, CACHED }`（Model.kt:64）
- `enum FrostGlassStage { Ready, Degraded, Empty, Failed }`（Model.kt:91）
- `class FrostGlassHost`：`dispatch(event): GlassState`；可读字段 `state / stage / reason / lastMark / stats`（Host.kt:56）
- `data class FrostGlassStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:14）

判据编号 ↔ 落点 `文件:行`：
- 判据①（四档内置 spec：NONE 全零、LIGHT 6/0.10/1.05/0.12、MEDIUM 12/0.18/1.15/0.18、HEAVY 20/0.26/1.25/0.24；自定义覆盖内置保持 mode 不变计 overridden）：内置表 Host.kt:29-33；覆盖写入 Host.kt:183（`customCache[working] = clean`），`overriddenCount+1` Host.kt:193。
- 判据②（supported=false 一律回落 NONE，模糊半径归零并清 tint 计 fallback）：`applyFallback` Host.kt:248-258（mode= NONE、spec=内置全零、supported=false、`fallbackCount+1`）；回落触发 Host.kt:113-115（SetMode）、Host.kt:197-199（SetSpec）、Host.kt:214-216（SetSupported(false)）。
- 判据③（blurRadiusDp 钳 [0,32]、tintAlpha 钳 [0,0.5]、saturate 钳 [1,1.5]，越界计 clamped）：Host.kt:155-160（三处 `coerceIn`），`clampedCount+1` Host.kt:169；borderAlpha 不在钳制口径内，原样透传。
- 判据④（自定义 spec blur > 16 自动降一档 mode 计 autoDown）：Host.kt:174-181（沿 `TIER_ORDER` 下移一档、下限 NONE，`autoDownCount+1`、degraded 置位）。
- 判据⑤（`SetMode(NONE)` 后 spec 保留可复用，再切回直接命中计 cached）：按档位缓存自定义规格 Host.kt:92；命中支路 Host.kt:117-128（`cachedCount+1`、标记 CACHED）；`Reset` 才清缓存 Host.kt:234。
- 判据⑥（四态 Ready / Degraded(有 fallback/autoDown) / Empty(未设模式) / Failed）：`refreshStage` Host.kt:263-270；Failed 携带 reason Host.kt:280-285。

### 2.2 包 B · 3D 地形隆起状态机

公开签名：
- `data class ReliefSpec(baseDp, amplitudeDp: Float, layers: Int, lightAzimuthDeg: Float)`（Model.kt:20）
- `data class ReliefState(spec, cameraTiltDeg: Float, meshVertices: Int)`（Model.kt:34）
- `sealed interface ReliefEvent`：`SetSpec(spec)` / `SetTilt(deg)` / `SetViewport(wDp, hDp)` / `Reset`（Model.kt:41-53）
- `enum ReliefMark { PLAIN, REJECTED, INVALID, CLAMPED, NORMALIZED, AUTODOWN, CAPPED }`（Model.kt:56）
- `enum ReliefStage { Ready, Degraded, Empty, Failed }`（Model.kt:80）
- `class TerrainReliefHost`：`dispatch(event): ReliefState`；可读字段 `state / stage / reason / lastMark / stats`（Host.kt:52）
- `data class TerrainReliefStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:13）

判据编号 ↔ 落点 `文件:行`：
- 判据①（baseDp 钳 [0,80]、amplitudeDp 钳 [0,120]、layers 钳 [1,5]，越界计 clamped）：Host.kt:104-108（三处 `coerceIn`），`clampedCount+1` Host.kt:126。
- 判据②（lightAzimuthDeg 归一到 [0,360)，越界取模计 normalized）：Host.kt:113（双取模归负角），Host.kt:114（越界判定），`normalizedCount+1` Host.kt:131。
- 判据③（cameraTiltDeg 钳 [0,60]；tilt > 45 时 layers 自动降 1 计 autoDown）：倾角钳制 Host.kt:154；降层支路 Host.kt:160-163（`autoDownCount+1`）；生效层数 `effectiveLayers` Host.kt:227-231（下限 1）。
- 判据④（meshVertices 按视口面积与 layers 估算：每 10000dp² 每层 120 顶点，上限 40000，超上限钳并计 capped）：`recomputeMesh` Host.kt:236-250；分段 Host.kt:242（`ceil(area/10000)`），顶点 Host.kt:243，封顶 Host.kt:244-245，`cappedCount+1` Host.kt:248。
- 判据⑤（视口 0 或负值进 Empty 未布局）：Host.kt:186-194（`viewportSet=false`、顶点归零、回 Empty）。
- 判据⑥（四态 Ready / Degraded(有 clamped/autoDown/capped) / Empty / Failed）：`refreshStage` Host.kt:257-264；Failed 携带 reason Host.kt:276-281。

### 2.3 包 C · 绢帛羊皮纸地图状态机

公开签名：
- `enum InkAge { FRESH, AGED, FADED }`（Model.kt:13）
- `data class ParchmentSpec(paperArgb: Int, inkArgb: Int, age: InkAge, vignette: Float)`（Model.kt:27）
- `data class ParchmentState(spec, mapScale: Float, labelsVisible: Boolean)`（Model.kt:41）
- `sealed interface ParchmentEvent`：`SetSpec(spec)` / `SetScale(s)` / `ToggleLabels` / `Reset`（Model.kt:48-58）
- `enum ParchmentMark { PLAIN, REJECTED, INVALID, CLAMPED, AUTOHIDDEN, IGNORED }`（Model.kt:63）
- `enum ParchmentStage { Ready, Degraded, Empty, Failed }`（Model.kt:84）
- `class MapParchmentHost`：`dispatch(event): ParchmentState`；可读字段 `state / stage / reason / lastMark / stats`（Host.kt:48）
- `data class MapParchmentStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:13）

判据编号 ↔ 落点 `文件:行`：
- 判据①（三龄墨水色：FRESH 0xFF1B1B1B、AGED 0xFF4A3B2A、FADED 0xFF7A6A55；未知 age 回落 AGED 计 invalid）：规范色表 Host.kt:37-41；兜底支路 Host.kt:100-104（缺表回落 AGED、`invalidCount+1`、degraded 置位）。枚举封闭，`else` 支路为前向兼容防御，当前类型系统不可构造未知 age。
- 判据②（vignette 钳 [0,0.6]，越界计 clamped）：Host.kt:110，`clampedCount+1` Host.kt:118。
- 判据③（mapScale < 0.6 自动隐藏地名标注计 autoHidden）：Host.kt:150（阈值判定），Host.kt:151-153（`autoHiddenCount+1`、degraded 置位）；标注显隐收口 `applyAutoHide` Host.kt:207-213。
- 判据④（mapScale 钳 [0.3,4.0]，越界计 clamped）：Host.kt:146，`clampedCount+1` Host.kt:157。
- 判据⑤（`ToggleLabels` 在 autoHidden 状态下不生效计 ignored）：Host.kt:175-178（`ignoredCount+1`、状态不动、标记 IGNORED）。
- 判据⑥（四态 Ready / Degraded(有 invalid/clamped/autoHidden) / Empty(未设 spec) / Failed）：`refreshStage` Host.kt:216-223；Failed 携带 reason Host.kt:233-238。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src -type d \( -name frostglass -o -name terrainrelief -o -name mapparchment \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/frostglass
core/src/main/java/io/legado/app/core/host/mapparchment
core/src/main/java/io/legado/app/core/host/terrainrelief
core/src/test/java/io/legado/app/core/host/frostglass
core/src/test/java/io/legado/app/core/host/mapparchment
core/src/test/java/io/legado/app/core/host/terrainrelief
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前 `ls` 实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE '(class|object|interface|enum class) (FrostGlassHost|FrostGlassStats|GlassMode|GlassSpec|GlassState|FrostGlassEvent|FrostGlassMark|FrostGlassStage|TerrainReliefHost|TerrainReliefStats|ReliefSpec|ReliefState|ReliefEvent|ReliefMark|ReliefStage|MapParchmentHost|MapParchmentStats|InkAge|ParchmentSpec|ParchmentState|ParchmentEvent|ParchmentMark|ParchmentStage)\b' core/src app/src | grep -vE '/(frostglass|terrainrelief|mapparchment)/'
```
输出：空（grep 退出码 1）；本单 12 文件之外无同名 class / object / interface / enum。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(FrostGlassHost|FrostGlassStats|GlassMode|GlassSpec|GlassState|FrostGlassEvent|FrostGlassMark|FrostGlassStage|TerrainReliefHost|TerrainReliefStats|ReliefSpec|ReliefState|ReliefEvent|ReliefMark|ReliefStage|MapParchmentHost|MapParchmentStats|InkAge|ParchmentSpec|ParchmentState|ParchmentEvent|ParchmentMark|ParchmentStage)\b' core/src app/src | grep -vE '/(frostglass|terrainrelief|mapparchment)/'
```
输出：空（grep 退出码 1）；三包新符号全仓无外部命中，无 main/test 同名冲突。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'frostglass|terrainrelief|mapparchment'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'frostglass|terrainrelief|mapparchment'
```
输出：空（0 行，grep 退出码 1）；本单三包路径在 `origin/green` 不存在。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：Host / Test 文件头已加显式同包 import（kotlin 允许同包显式 import，编译面无风险）；枚举条目各占一行；`when` 多语句分支全部用 `{ }` 包裹；未 import 不存在的顶层函数；Int/Float 无混乘混除；命名参数与 data class 字段逐字对账；未使用 `IntRange.end` / `split` 谓词重载 / `Char.isHexDigit()` 等不存在 API；未使用 `.dp/.sp` 等平台扩展属性。

2. core 纯净度（六个目录分包各跑一次）：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/frostglass
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/terrainrelief
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/mapparchment
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/frostglass
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/terrainrelief
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/mapparchment
```
末行原文（main 三包 + test 三包）：
```
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
```

3. 孤儿入口清单：
默认根口径（基线，对齐既有报告）：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文：
```
扫描声明 19 个；无外部引用 0 个：
```
补充复扫（`--roots` 指向本单三个 main 目录、`--globs FrostGlass* TerrainRelief* MapParchment*`，list 模式只列不拦）：
```
扫描声明 20 个；无外部引用 20 个：
```
备注：孤儿闸语料只扫 `app/src/main`，本层纯 JVM 契约尚未接壳层，测试引用不在其语料内；20 个待接线符号均为新层契约，非死链路，待接线单补 `--roots core/src/main/java/io/legado/app/core/host` 复扫。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 23-40、Host 有效行 191-228、Test 有效行 143-186。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`GlassState` / `ReliefState` / `ParchmentState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：磨砂玻璃链路接包 A（档位切换、自定义外观规格、设备模糊能力上报），地形隆起链路接包 B（地形规格、相机倾角、视口尺寸、网格估算），绢帛地图链路接包 C（纸色墨龄、缩放倍率、地名标注显隐）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark` / `Stats` / `Stage` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包的钳制 / 归一 / 降档 / 封顶 / 藏字阈值都是 companion 常量，接线侧不应在外部复刻一份数值口径。
- 回收面：三包缓存 / 开关都是 Host 内内存集合，不落盘；后续若要跨会话保留玻璃档位 / 地形视角 / 地图缩放，应另起持久化件，不要在本 Host 内引入 IO。包 A 的档位缓存、包 B 的网格估算、包 C 的标注开关均不写盘，进程重建后回到 Empty 哨兵。

### 5.2 反例与边界（逐条写兜底）

1. 空数据：包 A 未设模式时 `SetSupported(false)` 仍可回落并记录，不崩；包 B 未布局（视口 0 / 负）落 Empty，规格先到也不出顶点；包 C 未设 spec 时 `ToggleLabels` 被拒，不产生空快照。全程不抛异常、不留空白态。
2. 越界与非法入参：包 A 三个规格字段双向钳到窄域，borderAlpha 按口径不钳；包 B 基底 / 振幅 / 层数双向钳，方位角负角与超周角统一取模；包 C 暗角 / 缩放双向钳，NaN / ±Inf 走 Failed 支路，不产生 NaN 快照。
3. 重复与一次性：包 A 重复 `SetMode` 同档幂等，缓存命中只计 cached 不重复累计覆盖；包 B 倾角反复越过 45 度每次事件独立计 autoDown，网格重算不残留上一层；包 C 低缩放态下反复 `ToggleLabels` 一律计 ignored，不翻转开关；缩回 ≥0.6 后标注跟随开关恢复。
4. 能力回落与降级死路：包 A 设备不支持模糊时，切档 / 下发规格都被回落覆盖，须 `SetSupported(true)` 才恢复缓存档位；包 B 视口非法期间规格事件仍可改，但顶点保持 0；包 C autoHidden 期间标注开关被挡，须缩回阈值以上。
5. 能力兜底：包 A 自动降档在 NONE 档不再下移；包 B 降层到 1 层不再继续降，顶点封顶 40000 后不再增长；包 C 墨龄兜底色固定 AGED，枚举前向新增条目时 `else` 支路计 invalid 而不崩溃。包 B 网格分段按 `ceil(area/10000)` 向上取整，不足一段按一段计，避免小视口顶点被抹零。

### 5.3 认知成本

- 本单延续既有 HostState/Mark/Stats/Stage 口径，每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats；上手只需理解「事件进、快照出」一条主线。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 normalized/capped 键位，包 B 无 overridden/fallback/ignored 键位，包 C 无 fallback/autoDown/capped 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 降级标记口径：包 A `degraded` 一次性置位（fallback / autoDown / clamped 任一发生），包 B 同口径（clamped / normalized / autoDown / capped），包 C 同口径（invalid / clamped / autoHidden）；复位只走 `Reset` 或重建 Host，不在常规事件里清零。
- 保留位说明：三包 `Stage.Failed` 由非有限浮点输入触发；包 C 的未知墨龄 `else` 支路在封闭枚举下当前不可达，属前向兼容防御，验收勿把「else 不可达」误读为缺迁移分支。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：44 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`FrostGlassHost` / `TerrainReliefHost` / `MapParchmentHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为磨砂玻璃域、地形隆起域、绢帛地图域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 阈值口径收口：包 A 钳制域 [0,32]/[0,0.5]/[1,1.5] 与降档阈值 16dp、包 B 钳制域 [0,80]/[0,120]/[1,5] 与降层阈值 45°、包 C 钳制域 [0,0.6]/[0.3,4.0] 与藏字阈值 0.6 均在 companion 常量内，壳层不要再另立一套阈值表。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的设备模糊能力由壳层 `SetSupported` 上报，Host 不自取平台能力；包 B 的网格顶点数是估算口径，渲染层不得把该值当精确三角面数；包 C 的纸色 / 墨色 ARGB 由壳层选色注入，Host 只按墨龄收口墨水规范色，落盘与读档归后续持久化件，本层只出内存快照。

## 8. 回执

域: core/host/{frostglass,terrainrelief,mapparchment}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W413 | 新建 12 | 测试 44 条 | 判废 0 | 对照组 0
