# 写码报告 W-529 · 批单一单三包（宿主状态机三件 ×3）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{shelffrieze,inkterreverte,readingarmarium}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3）：
  - 包 A `core/src/main/java/io/legado/app/core/host/shelffrieze/`：`ShelffriezeModel.kt`（73 行）、`ShelffriezeHost.kt`（243 行）、`ShelffriezeStats.kt`（38 行）；测试 `core/src/test/java/io/legado/app/core/host/shelffrieze/ShelffriezeHostTest.kt`（184 行，16 例）。
  - 包 B `core/src/main/java/io/legado/app/core/host/inkterreverte/`：`InkterreverteModel.kt`（73 行）、`InkterreverteHost.kt`（243 行）、`InkterreverteStats.kt`（38 行）；测试 `core/src/test/java/io/legado/app/core/host/inkterreverte/InkterreverteHostTest.kt`（183 行，16 例）。
  - 包 C `core/src/main/java/io/legado/app/core/host/readingarmarium/`：`ReadingarmariumModel.kt`（73 行）、`ReadingarmariumHost.kt`（245 行）、`ReadingarmariumStats.kt`（38 行）；测试 `core/src/test/java/io/legado/app/core/host/readingarmarium/ReadingarmariumHostTest.kt`（170 行，15 例）。
- 12 件物理行合计 1601 行；单文件均 ≤600 行（最高 245 行）。纯 JVM：仅用 kotlin 标准库与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟 / 线程 / 随机数。
- 本单未碰 `core/host` 其他子目录、`core/text/layout`、`core/bubble`、`core/chronicle`、`core/a2`、`app/src/main/java/io/legado/app/help/*`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`；除本报告外未改 `docs/*`。未执行任何 git 写操作。

## 2. 三包契约（判据 ↔ 文件:行）

### 2.1 包 A · 檐壁 shelffrieze（壁带高度 / 浮雕块数 → 叙事节奏 / 断裂）

公开签名：
- `data class FriezeSpec(bandHeightMm: Float, reliefBlockCount: Int)`（ShelffriezeModel.kt:15）
- `data class FriezeState(spec: FriezeSpec, narrative: Float, interrupted: Boolean)`（ShelffriezeModel.kt:27）
- `sealed interface ShelffriezeEvent`：`SetHeight(v)` / `SetBlocks(n)` / `Reset`（ShelffriezeModel.kt:34）
- `enum class ShelffriezeMark`：`PLAIN / CLAMPED / INTERRUPTED / IDEMPOTENT / REJECTED / INVALID`（ShelffriezeModel.kt:47）
- `enum class ShelffriezeStage`：`Ready / Degraded / Empty / Failed`（ShelffriezeModel.kt:68）
- `class ShelffriezeHost`：`dispatch(event): FriezeState`；可读字段 `state / stage / reason / lastMark / stats`（ShelffriezeHost.kt:18、98）
- `data class ShelffriezeStats`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ShelffriezeStats.kt:13、24、34）

判据落点：
- 判据 ①（bandHeightMm 钳到 [40,400]，越界计 clamped）：ShelffriezeHost.kt:22-25 常量 `HEIGHT_MIN/HEIGHT_MAX`；ShelffriezeHost.kt:107 `onSetHeight`；ShelffriezeHost.kt:117 `coerceIn`。
- 判据 ②（reliefBlockCount 钳到 [1,24]，越界计 clamped）：ShelffriezeHost.kt:28-31 常量 `BLOCKS_MIN/BLOCKS_MAX`；ShelffriezeHost.kt:146 `onSetBlocks`；ShelffriezeHost.kt:156 `coerceIn`。
- 判据 ③（narrative = min(1, 壁高/400×0.5 + 块数/24×0.5)，钳到 [0,1]）：ShelffriezeHost.kt:200 `recompute`；ShelffriezeHost.kt:203 `coerceIn(0f, NARRATIVE_MAX)`。
- 判据 ④（块数为偶数 → interrupted=true，计 interrupted）：ShelffriezeHost.kt:207 `isInterrupted`；ShelffriezeHost.kt:130 计数（块数事件归属维度）；ShelffriezeHost.kt:120 壁高事件只回读标记。
- 判据 ⑤（同 height+blocks 幂等，计 idempotent）：ShelffriezeHost.kt:121、160 幂等分支；不改状态、不重复计成功。
- 判据 ⑥（Ready / Degraded（有 clamped/interrupted）/ Empty（未设壁高）/ Failed）：ShelffriezeHost.kt:211 `refreshStage`；ShelffriezeHost.kt:215 分支收口。

### 2.2 包 B · 绿土墨 inkterreverte（绿泥比例 / 研磨时长 → 灰绿底调 / 发黄）

公开签名：
- `data class TerreverteSpec(glauconiteRatio: Float, grindMinutes: Int)`（InkterreverteModel.kt:15）
- `data class TerreverteState(spec: TerreverteSpec, undertone: Float, yellowed: Boolean)`（InkterreverteModel.kt:27）
- `sealed interface InkterreverteEvent`：`SetGlauconite(v)` / `SetMinutes(m)` / `Reset`（InkterreverteModel.kt:34）
- `enum class InkterreverteMark`：`PLAIN / CLAMPED / YELLOWED / IDEMPOTENT / REJECTED / INVALID`（InkterreverteModel.kt:47）
- `enum class InkterreverteStage`：`Ready / Degraded / Empty / Failed`（InkterreverteModel.kt:68）
- `class InkterreverteHost`：`dispatch(event): TerreverteState`；可读字段 `state / stage / reason / lastMark / stats`（InkterreverteHost.kt:18、98）
- `data class InkterreverteStats`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（InkterreverteStats.kt:13、24、34）

判据落点：
- 判据 ①（glauconiteRatio 钳到 [0,1]，越界计 clamped）：InkterreverteHost.kt:22-25 常量 `RATIO_MIN/RATIO_MAX`；InkterreverteHost.kt:107 `onSetGlauconite`；InkterreverteHost.kt:117 `coerceIn`。
- 判据 ②（grindMinutes 钳到 [0,120]，越界计 clamped）：InkterreverteHost.kt:28-31 常量 `MINUTES_MIN/MINUTES_MAX`；InkterreverteHost.kt:146 `onSetMinutes`；InkterreverteHost.kt:156 `coerceIn`。
- 判据 ③（undertone = min(1, 比例×0.6 + 时长/120×0.4)，钳到 [0,1]）：InkterreverteHost.kt:200 `recompute`；InkterreverteHost.kt:203 `coerceIn(0f, UNDERTONE_MAX)`。
- 判据 ④（grindMinutes > 90 → yellowed=true，计 yellowed）：InkterreverteHost.kt:46 阈值 `YELLOW_GATE`；InkterreverteHost.kt:207 `isYellowed`；InkterreverteHost.kt:131 计数（时长事件归属维度）；InkterreverteHost.kt:121 比例事件只回读标记。
- 判据 ⑤（同 ratio+minutes 幂等，计 idempotent）：InkterreverteHost.kt:121、160 幂等分支。
- 判据 ⑥（Ready / Degraded（有 clamped/yellowed）/ Empty（未设绿泥）/ Failed）：InkterreverteHost.kt:211 `refreshStage`；InkterreverteHost.kt:215 分支收口。

### 2.3 包 C · 阅读藏书橱 readingarmarium（格层数 / 卷册数 → 检索可达 / 受潮）

公开签名：
- `data class ArmariumSpec(shelfCount: Int, volumeCount: Int)`（ReadingarmariumModel.kt:15）
- `data class ArmariumState(spec: ArmariumSpec, retrievability: Float, damp: Boolean)`（ReadingarmariumModel.kt:27）
- `sealed interface ReadingarmariumEvent`：`SetShelves(n)` / `SetVolumes(n)` / `Reset`（ReadingarmariumModel.kt:34）
- `enum class ReadingarmariumMark`：`PLAIN / CLAMPED / DAMP / IDEMPOTENT / REJECTED / INVALID`（ReadingarmariumModel.kt:47）
- `enum class ReadingarmariumStage`：`Ready / Degraded / Empty / Failed`（ReadingarmariumModel.kt:68）
- `class ReadingarmariumHost`：`dispatch(event): ArmariumState`；可读字段 `state / stage / reason / lastMark / stats`（ReadingarmariumHost.kt:21、104）
- `data class ReadingarmariumStats`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ReadingarmariumStats.kt:13、24、34）

判据落点：
- 判据 ①（shelfCount 钳到 [1,8]，越界计 clamped）：ReadingarmariumHost.kt:25-28 常量 `SHELF_MIN/SHELF_MAX`；ReadingarmariumHost.kt:113 `onSetShelves`；ReadingarmariumHost.kt:119 `coerceIn`。
- 判据 ②（volumeCount 钳到 [10,600]，越界计 clamped）：ReadingarmariumHost.kt:31-34 常量 `VOLUME_MIN/VOLUME_MAX`；ReadingarmariumHost.kt:148 `onSetVolumes`；ReadingarmariumHost.kt:158 `coerceIn`。
- 判据 ③（retrievability = min(1, 格层/8×0.4 + 卷册/600×0.6)，钳到 [0,1]）：ReadingarmariumHost.kt:202 `recompute`；ReadingarmariumHost.kt:205 `coerceIn(0f, RETRIEVABILITY_MAX)`。
- 判据 ④（shelfCount >= 7 → damp=true，计 damp）：ReadingarmariumHost.kt:52 阈值 `DAMP_GATE`；ReadingarmariumHost.kt:209 `isDamp`；ReadingarmariumHost.kt:130 计数（格层事件归属维度）；ReadingarmariumHost.kt:121 卷册事件只回读标记。
- 判据 ⑤（同 shelves+volumes 幂等，计 idempotent）：ReadingarmariumHost.kt:120、160 幂等分支。
- 判据 ⑥（Ready / Degraded（有 clamped/damp）/ Empty（未设格层）/ Failed）：ReadingarmariumHost.kt:213 `refreshStage`；ReadingarmariumHost.kt:217 分支收口。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'shelffrieze|inkterreverte|readingarmarium'
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkterreverte
core/src/main/java/io/legado/app/core/host/readingarmarium
core/src/main/java/io/legado/app/core/host/shelffrieze
core/src/test/java/io/legado/app/core/host/inkterreverte
core/src/test/java/io/legado/app/core/host/readingarmarium
core/src/test/java/io/legado/app/core/host/shelffrieze
```
仅命中本单新建的三个 main 目录 + 三个 test 目录。

### 3.2 类名层

命令：
```
grep -rn 'class ShelffriezeHost\|class InkterreverteHost\|class ReadingarmariumHost' core/src app/src
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkterreverte/InkterreverteHost.kt:18:class InkterreverteHost {
core/src/main/java/io/legado/app/core/host/readingarmarium/ReadingarmariumHost.kt:21:class ReadingarmariumHost {
core/src/main/java/io/legado/app/core/host/shelffrieze/ShelffriezeHost.kt:18:class ShelffriezeHost {
core/src/test/java/io/legado/app/core/host/inkterreverte/InkterreverteHostTest.kt:17:class InkterreverteHostTest {
core/src/test/java/io/legado/app/core/host/readingarmarium/ReadingarmariumHostTest.kt:17:class ReadingarmariumHostTest {
core/src/test/java/io/legado/app/core/host/shelffrieze/ShelffriezeHostTest.kt:17:class ShelffriezeHostTest {
```
全部为本单自定义定义，无既有同名 Host 类。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(FriezeSpec|FriezeState|ShelffriezeEvent|ShelffriezeMark|ShelffriezeStage|ShelffriezeHost|ShelffriezeStats|TerreverteSpec|TerreverteState|InkterreverteEvent|InkterreverteMark|InkterreverteStage|InkterreverteHost|InkterreverteStats|ArmariumSpec|ArmariumState|ReadingarmariumEvent|ReadingarmariumMark|ReadingarmariumStage|ReadingarmariumHost|ReadingarmariumStats)\b' core/src app/src | grep -vE 'core/src/(main|test)/java/io/legado/app/core/host/(shelffrieze|inkterreverte|readingarmarium)/'
```
输出：无命中（退出码 1）。本单三包目录之外，core/src 与 app/src 均无同名简单类型。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -iE 'shelffrieze|inkterreverte|readingarmarium'
```
输出：无命中（退出码 1）。本单 12 个文件 HEAD 中 0 行。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -iE 'shelffrieze|inkterreverte|readingarmarium'
```
输出：无命中（退出码 1）。本单三包路径在远支 0 行。

## 4. 四闸末行原文

### 闸 1 · 语法级预检（kotlin-syntax-lint）

- 全量脚本 `python3 data_scripts/kotlin-syntax-lint.py <files>` 在本仓并发负载下复现 rc=124 超时（脚本内 S7/S8 依赖全仓 glob 收集声明表，单文件驱动同样挂在该段）。按派单提示改为逐文件驱动 S1/S2/S4 纯函数复核（另带 S6 internal import、S3 style-only-params），驱动脚本落 `/tmp/fast_lint_w529.py`（临时脚本，不入仓）。
- 逐文件复核命令：
```
python3 /tmp/fast_lint_w529.py
```
末行原文：
```
FAST-LINT S1/S2/S4+S6/S3: PASS（12 个文件）
```
- 如实说明：S7（可见性传递）、S8（符号出处 / 包归属）两条依赖全仓扫描的机检本地未复跑，随云端 CI 全量 lint 确认；本单未据此谎报全量 PASS。

### 闸 2 · core 纯净度

命令：
```
python3 data_scripts/check-core-purity.py
```
末行原文：
```
✓ core 纯净：3901 个 .kt 无平台/androidx 与 ui 反向依赖
```

### 闸 3 · 孤儿入口清单

命令：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文：
```
扫描声明 19 个；无外部引用 0 个：
```
备注：孤儿闸默认扫描根不含 `core/host` 新子目录；本单三包公开符号暂无生产调用方，待壳层接线（见 §7 交接）。

### 闸 4 · 行数预算

命令：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND，物理行最高 245（ReadingarmariumHost.kt）。

## 5. 二阶三阶影响 / 反例边界 / 认知成本

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`FriezeState` / `TerreverteState` / `ArmariumState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把手势翻译成事件，不能就地改状态。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；状态不可变快照让接线侧无需担心并发改状态。Stats 七字段在三包同构（eventTotal / rejectedCount / failedCount / clampedCount / 特征计数 / idempotentCount / successCount），后续若出第四个宿主状态机可照此模板，但按 siblingFree 口径不得预先抽公共基类。
- 三阶后果：阈值与系数全部集中在 Host 私有 companion（钳制边界、饱和上限、触发阈值 / 权重），日后调参只改常量、不动迁移逻辑；命名前缀（Frieze*/Terreverte*/Armarium*）跨包引用时须显式 FQN，避免与既有 host 包简单类型撞名。

### 5.2 反例与边界（逐条写兜底）

1. 空数据：未设壁高 / 绿泥 / 格层一律落 `Empty`，不抛异常；第二字段先于第一字段发送（先设块数 / 时长 / 卷册）被拒入，快照保持空态，记 `rejectedCount`，不产生半成品规格。
2. 双向越界钳制：低于下限与高于上限各钳到对应边界，钳制只在成功路径记一次 `clampedCount`；钳后值立即参与公式重算与特征判定。
3. 非有限浮点：包 A 壁高、包 B 绿泥比例收到 `NaN` / `±Infinity` 时进 `Failed` 终端，后续事件一律拒入；快照内不出现 NaN，`reason` 携带可读原因；`Reset` 可从 Failed 退回 Empty。
4. 幂等：同一归一化配对连发，状态不漂移、不重复计成功，只记 `idempotentCount`，`lastMark = IDEMPOTENT`；钳制后重复提交仍记 clamped，不误记 idempotent。
5. 极端配比：满配输入（壁高 400 / 24 块、比例 1 / 120 分钟、8 层 / 600 卷）叙事 / 底调 / 可达饱和到 1.0；下限配比收束到最小正值，不越界、不出现负归一值。
6. 降级锁存：发生过 clamped / interrupted / yellowed / damp 后保持 `Degraded`，只有 `Reset` 才清降级位；Reset 不清累计统计（eventTotal 等保留）。
7. 阈值边界：发黄判定为严格大于 90（90 分钟不发黄）；受潮判定为大于等于 7（7 层即受潮）；偶数判定按钳制后块数取模。

### 5.3 认知成本

- 每包三件套：Model（Spec / State / Event / Mark / Stage）、Host（迁移器）、Stats（只读累计）；上手主线只有一条「事件进、快照出」。
- Stats 中 `failedCount` 在包 C 恒为 0（见 §8 观察项），是对齐三包统计契约的保留字段位，不是漏实现；`rejectedCount` 口径为空态 / Failed 下被挡回的动作，与钳制、特征计数互不重叠。
- 同包内裸引用 Model 类型无需显式 import；跨包引用本包符号须走全限定名。Host 私有 companion 只放阈值常量，不嵌套类型；伴生对象只放 `val Empty`。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：47 条 `@Test`（16 + 16 + 15）未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理独立重算每条判据。断言中的参考值（0.27083333 叙事、0.5 底调混合、0.21 可达、满配饱和 1.0、下限 0.07083333 / 0.06 可达）为参考实现口径，不作单测通过凭证。
- S7 可见性 / S8 符号出处与包归属机检：依赖全仓 glob，本地未复跑，随 CI 全量 lint 确认。
- 壳层接线：三包公开状态机暂无生产调用方，地图 / 阅读页对应控件尚未接线，不在本单。
- 未执行任何 git 写操作：未 add / commit / push / stash / checkout / restore。

## 7. 交接

- 待壳层接线：`ShelffriezeHost` / `InkterreverteHost` / `ReadingarmariumHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为檐壁工艺域、绿土墨色域、藏书检索域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫。
- 同名类型口径：3.3 符号层已确认本单简单类型在 core/host 其他包与 app/src 无同名；后续若两路口径需要合并，应按 FQN 核对，本单未改任何既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。

## 8. 新发现问题

- 观察项（待裁）：`check-orphan-entries.py` 默认扫描根不含 `core/host` 新子目录，本单三包公开符号零外部引用也不会被闸报出；是否在闸配置补 host 根目录，交主控裁决。
- 观察项（已入队）：readingarmarium 两个入参均为 Int，契约事件集不存在非有限浮点入口，`Failed` 分支与 `failedCount` 字段保留但公开事件不可达，`failedCount` 恒 0；待后续若扩展 Float 入参，再接对应触发路径，当前不补死代码分支。
- 观察项（已处置）：包 A 在块数未设前由 `heightKnown` 守卫，避免默认块数 1 被偶数判定误判断裂；包 B 时长事件、包 C 卷册事件在首字段未设前一律拒入，该边界已写入 Host KDoc 与 `fresh host starts empty` / `set second before first is rejected` 等测试，复核无遗漏。
- 观察项（已处置）：全仓并发负载下 kotlin-syntax-lint 全量脚本 rc=124 超时可复现，本单按既有约定降级为逐文件 S1/S2/S4 复核，S7/S8 留待 CI；未在本地谎报全量 PASS。

## 9. 回执

域: core/host/{shelffrieze,inkterreverte,readingarmarium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W529 | 新建 12 | 测试 47 条 | 判废 0 | 对照组 0
