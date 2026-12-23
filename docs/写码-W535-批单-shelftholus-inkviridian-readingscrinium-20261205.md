# 写码报告 W-535 · 批单一单三包（宿主状态机三件 ×3）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{shelftholus,inkviridian,readingscrinium}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3）：
  - 包 A `core/src/main/java/io/legado/app/core/host/shelftholus/`：`ShelftholusModel.kt`（72 行）、`ShelftholusHost.kt`（264 行）、`ShelftholusStats.kt`（38 行）；测试 `core/src/test/java/io/legado/app/core/host/shelftholus/ShelftholusHostTest.kt`（179 行，16 例）。
  - 包 B `core/src/main/java/io/legado/app/core/host/inkviridian/`：`InkviridianModel.kt`（72 行）、`InkviridianHost.kt`（255 行）、`InkviridianStats.kt`（38 行）；测试 `core/src/test/java/io/legado/app/core/host/inkviridian/InkviridianHostTest.kt`（189 行，17 例）。
  - 包 C `core/src/main/java/io/legado/app/core/host/readingscrinium/`：`ReadingscriniumModel.kt`（72 行）、`ReadingscriniumHost.kt`（258 行）、`ReadingscriniumStats.kt`（38 行）；测试 `core/src/test/java/io/legado/app/core/host/readingscrinium/ReadingscriniumHostTest.kt`（169 行，15 例）。
- 12 件物理行合计 1644 行；单文件均 ≤600 行（最高 264 行）。纯 JVM：仅用 kotlin 标准库（`kotlin.math.min`）与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟 / 线程 / 随机数。
- 开工前已 `git ls-files core/src/*/java/io/legado/app/core/host/<包名>/*` 三包各查一遍，0 命中，无撞名。本单未碰 `core/host` 其他子目录、`core/text/layout`、`core/bubble`、`core/chronicle`、`core/a2`、`app/src/main/java/io/legado/app/help/*`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`；除本报告外未改 `docs/*`。未执行任何 git 写操作。

## 2. 三包契约（判据 ↔ 文件:行）

### 2.1 包 A · 圆顶饰 shelftholus（穹顶半径 / 分肋数 → 收束聚顶 / 凹陷）

公开签名：
- `data class TholusSpec(domeRadiusMm: Float, ribCount: Int)`（ShelftholusModel.kt:14）
- `data class TholusState(spec: TholusSpec, convergence: Float, sunken: Boolean)`（ShelftholusModel.kt:26）
- `sealed interface ShelftholusEvent`：`SetRadius(v)` / `SetRibs(n)` / `Reset`（ShelftholusModel.kt:33）
- `enum class ShelftholusMark`：`PLAIN / CLAMPED / SUNKEN / IDEMPOTENT / REJECTED / INVALID`（ShelftholusModel.kt:46）
- `enum class ShelftholusStage`：`Ready / Degraded / Empty / Failed`（ShelftholusModel.kt:67）
- `class ShelftholusHost`：`dispatch(event): TholusState`；可读字段 `state / stage / reason / lastMark / stats`（ShelftholusHost.kt:110、59、67、75、79）
- `data class ShelftholusStats`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ShelftholusStats.kt:13、24、36）

判据落点：
- 判据 ①（domeRadiusMm 钳到 [20,400]，越界计 clamped）：ShelftholusHost.kt:28-31 常量 `RADIUS_MIN/RADIUS_MAX`；ShelftholusHost.kt:119 `onSetRadius`；ShelftholusHost.kt:137 `coerceIn`。
- 判据 ②（ribCount 钳到 [4,24]，越界计 clamped）：ShelftholusHost.kt:34-37 常量 `RIBS_MIN/RIBS_MAX`；ShelftholusHost.kt:161 `onSetRibs`；ShelftholusHost.kt:179 `coerceIn`。
- 判据 ③（convergence = min(1, 半径/400×0.5 + 肋数/24×0.5)，钳到 [0,1]）：ShelftholusHost.kt:203 `recomputeConvergence`；ShelftholusHost.kt:207 `coerceIn(0f, CONVERGENCE_MAX)`。
- 判据 ④（domeRadiusMm < ribCount×8 → sunken=true，计 sunken）：ShelftholusHost.kt:59 换算系数 `SUNKEN_PER_RIB`；ShelftholusHost.kt:211 `isSunken`；ShelftholusHost.kt:192 计数（肋数事件归属维度）；ShelftholusHost.kt:143 半径事件只回读标记。
- 判据 ⑤（同半径同肋数幂等，计 idempotent）：ShelftholusHost.kt:129、171 幂等早退分支；不改状态、不重复计成功。
- 判据 ⑥（Ready / Degraded（clamped / sunken）/ Empty（未设穹径）/ Failed）：ShelftholusHost.kt:231 `refreshStage`；ShelftholusHost.kt:235 分支收口。

### 2.2 包 B · 铬绿墨 inkviridian（氧化铬比例 / 研磨时长 → 冷翠沉着 / 发黑）

公开签名：
- `data class ViridianSpec(chromeOxideRatio: Float, grindMinutes: Int)`（InkviridianModel.kt:14）
- `data class ViridianState(spec: ViridianSpec, depth: Float, blackened: Boolean)`（InkviridianModel.kt:26）
- `sealed interface InkviridianEvent`：`SetOxide(v)` / `SetMinutes(m)` / `Reset`（InkviridianModel.kt:33）
- `enum class InkviridianMark`：`PLAIN / CLAMPED / BLACKENED / IDEMPOTENT / REJECTED / INVALID`（InkviridianModel.kt:46）
- `enum class InkviridianStage`：`Ready / Degraded / Empty / Failed`（InkviridianModel.kt:67）
- `class InkviridianHost`：`dispatch(event): ViridianState`；可读字段 `state / stage / reason / lastMark / stats`（InkviridianHost.kt:104、56、64、72、76）
- `data class InkviridianStats`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（InkviridianStats.kt:13、24、36）

判据落点：
- 判据 ①（chromeOxideRatio 钳到 [0,1]，越界计 clamped）：InkviridianHost.kt:28-31 常量 `RATIO_MIN/RATIO_MAX`；InkviridianHost.kt:113 `onSetOxide`；InkviridianHost.kt:131 `coerceIn`。
- 判据 ②（grindMinutes 钳到 [0,150]，越界计 clamped）：InkviridianHost.kt:34-37 常量 `MINUTES_MIN/MINUTES_MAX`；InkviridianHost.kt:155 `onSetMinutes`；InkviridianHost.kt:172 `coerceIn`。
- 判据 ③（depth = min(1, 比例×0.7 + 时长/150×0.3)，钳到 [0,1]）：InkviridianHost.kt:196 `recomputeDepth`；InkviridianHost.kt:199 `coerceIn(0f, DEPTH_MAX)`。
- 判据 ④（grindMinutes > 120 → blackened=true，计 blackened）：InkviridianHost.kt:52 阈值 `BLACKEN_GATE`；InkviridianHost.kt:203 `isBlackened`；InkviridianHost.kt:185 计数（时长事件归属维度）；InkviridianHost.kt:136 比例事件只回读标记。
- 判据 ⑤（同比例同时长幂等，计 idempotent）：InkviridianHost.kt:123、164 幂等早退分支。
- 判据 ⑥（Ready / Degraded（clamped / blackened）/ Empty（未设氧化铬）/ Failed）：InkviridianHost.kt:222 `refreshStage`；InkviridianHost.kt:226 分支收口。

### 2.3 包 C · 阅读卷轴匣 readingscrinium（格位宽度 / 卷轴数 → 抽取顺手 / 挤压）

公开签名：
- `data class ScriniumSpec(slotWidthMm: Int, scrollCount: Int)`（ReadingscriniumModel.kt:14）
- `data class ScriniumState(spec: ScriniumSpec, extraction: Float, squeezed: Boolean)`（ReadingscriniumModel.kt:26）
- `sealed interface ReadingscriniumEvent`：`SetWidth(n)` / `SetScrolls(n)` / `Reset`（ReadingscriniumModel.kt:33）
- `enum class ReadingscriniumMark`：`PLAIN / CLAMPED / SQUEEZED / IDEMPOTENT / REJECTED / INVALID`（ReadingscriniumModel.kt:46）
- `enum class ReadingscriniumStage`：`Ready / Degraded / Empty / Failed`（ReadingscriniumModel.kt:67）
- `class ReadingscriniumHost`：`dispatch(event): ScriniumState`；可读字段 `state / stage / reason / lastMark / stats`（ReadingscriniumHost.kt:110、62、70、78、82）
- `data class ReadingscriniumStats`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ReadingscriniumStats.kt:13、24、36）

判据落点：
- 判据 ①（slotWidthMm 钳到 [60,600]，越界计 clamped）：ReadingscriniumHost.kt:31-34 常量 `WIDTH_MIN/WIDTH_MAX`；ReadingscriniumHost.kt:119 `onSetWidth`；ReadingscriniumHost.kt:133 `coerceIn`。
- 判据 ②（scrollCount 钳到 [1,120]，越界计 clamped）：ReadingscriniumHost.kt:37-40 常量 `SCROLL_MIN/SCROLL_MAX`；ReadingscriniumHost.kt:157 `onSetScrolls`；ReadingscriniumHost.kt:174 `coerceIn`。
- 判据 ③（extraction = min(1, 格宽/600×0.6 + (120−卷轴数)/120×0.4)，钳到 [0,1]）：ReadingscriniumHost.kt:198 `recomputeExtraction`；ReadingscriniumHost.kt:202 `coerceIn(0f, EXTRACTION_MAX)`。
- 判据 ④（scrollCount > 90 → squeezed=true，计 squeezed）：ReadingscriniumHost.kt:58 阈值 `SQUEEZE_GATE`；ReadingscriniumHost.kt:206 `isSqueezed`；ReadingscriniumHost.kt:187 计数（卷轴数事件归属维度）；ReadingscriniumHost.kt:139 格宽事件只回读标记。
- 判据 ⑤（同宽同卷轴数幂等，计 idempotent）：ReadingscriniumHost.kt:125、166 幂等早退分支。
- 判据 ⑥（Ready / Degraded（clamped / squeezed）/ Empty（未设格宽）/ Failed）：ReadingscriniumHost.kt:225 `refreshStage`；ReadingscriniumHost.kt:229 分支收口。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'shelftholus|inkviridian|readingscrinium'
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkviridian
core/src/main/java/io/legado/app/core/host/readingscrinium
core/src/main/java/io/legado/app/core/host/shelftholus
core/src/test/java/io/legado/app/core/host/inkviridian
core/src/test/java/io/legado/app/core/host/readingscrinium
core/src/test/java/io/legado/app/core/host/shelftholus
```
仅命中本单新建的三个 main 目录 + 三个 test 目录。

### 3.2 类名层

命令：
```
grep -rn 'class ShelftholusHost\|class InkviridianHost\|class ReadingscriniumHost' core/src app/src
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkviridian/InkviridianHost.kt:24:class InkviridianHost {
core/src/main/java/io/legado/app/core/host/readingscrinium/ReadingscriniumHost.kt:27:class ReadingscriniumHost {
core/src/main/java/io/legado/app/core/host/shelftholus/ShelftholusHost.kt:24:class ShelftholusHost {
core/src/test/java/io/legado/app/core/host/inkviridian/InkviridianHostTest.kt:16:class InkviridianHostTest {
core/src/test/java/io/legado/app/core/host/readingscrinium/ReadingscriniumHostTest.kt:16:class ReadingscriniumHostTest {
core/src/test/java/io/legado/app/core/host/shelftholus/ShelftholusHostTest.kt:16:class ShelftholusHostTest {
```
全部为本单自定义定义，无既有同名 Host 类。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(TholusSpec|TholusState|ShelftholusEvent|ShelftholusMark|ShelftholusStage|ShelftholusHost|ShelftholusStats|ViridianSpec|ViridianState|InkviridianEvent|InkviridianMark|InkviridianStage|InkviridianHost|InkviridianStats|ScriniumSpec|ScriniumState|ReadingscriniumEvent|ReadingscriniumMark|ReadingscriniumStage|ReadingscriniumHost|ReadingscriniumStats)\b' core/src app/src | grep -vE 'core/src/(main|test)/java/io/legado/app/core/host/(shelftholus|inkviridian|readingscrinium)/'
```
输出：无命中（退出码 1）。本单三包目录之外，core/src 与 app/src 均无同名简单类型。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -iE 'shelftholus|inkviridian|readingscrinium'
```
输出：无命中（退出码 1）。本单 12 个文件 HEAD 中 0 行。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -iE 'shelftholus|inkviridian|readingscrinium'
```
输出：无命中（退出码 1）。本单三包路径在远支 0 行。

## 4. 四闸末行原文

### 闸 1 · 语法级预检（kotlin-syntax-lint）

- 全量脚本 `python3 data_scripts/kotlin-syntax-lint.py <12 文件>` 在本仓并发负载下复现 rc=124 超时（脚本内部 S7/S8 依赖全仓 glob 收集声明表，单文件驱动同样挂在该段）。按派单提示改为逐文件驱动 S1/S2/S4 纯函数复核（另带 S6 internal import、S3 style-only-params），驱动脚本落 `/tmp/fast_lint_w535.py`（临时脚本，不入仓）。
- 逐文件复核命令：
```
python3 /tmp/fast_lint_w535.py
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
✓ core 纯净：3987 个 .kt 无平台/androidx 与 ui 反向依赖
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
12 件全部 IN-BAND，物理行最高 264（ShelftholusHost.kt）；行预算闸只报不拦，本单无超档。

## 5. 二阶三阶影响 / 反例边界 / 认知成本

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`TholusState` / `ViridianState` / `ScriniumState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把手势翻译成事件，不能就地改状态。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；状态不可变快照让接线侧无需担心并发改状态。Stats 七字段在三包同构（eventTotal / rejectedCount / failedCount / clampedCount / 特征计数 / idempotentCount / successCount），后续若出第四个宿主状态机可照此模板，但按 siblingFree 口径不得预先抽公共基类。
- 三阶后果：阈值与系数全部集中在 Host 私有 companion（钳制边界、饱和上限、触发阈值 / 权重），日后调参只改常量、不动迁移逻辑；命名前缀（Tholus*/Viridian*/Scrinium*）跨包引用时须显式 FQN，避免与既有 host 包简单类型撞名。

### 5.2 反例与边界（逐条写兜底）

1. 空数据：未设穹径 / 氧化铬 / 格宽一律落 `Empty`，不抛异常；第二字段先于第一字段发送（先设肋数 / 时长 / 卷轴数）被拒入，快照保持空态，记 `rejectedCount`，不产生半成品规格。
2. 双向越界钳制：低于下限与高于上限各钳到对应边界，钳制只在成功路径记一次 `clampedCount`；钳后值立即参与公式重算与特征判定。
3. 非有限浮点：包 A 穹径、包 B 氧化铬比例收到 `NaN` / `±Infinity` 时进 `Failed` 终端，后续事件一律拒入；快照内不出现 NaN，`reason` 携带可读原因；`Reset` 可从 Failed 退回 Empty。
4. 幂等：同一归一化配对连发，状态不漂移、不重复计成功，只记 `idempotentCount`，`lastMark = IDEMPOTENT`；钳制后重复提交仍记 clamped，不误记 idempotent。
5. 极端配比：满配输入（半径 400 / 24 肋、比例 1 / 150 分钟、600 宽 / 1 卷）聚顶 / 沉着 / 顺手饱和到 1.0 附近；下限配比收束到最小正值（包 C 下限 0.06），不越界、不出现负归一值。
6. 降级锁存：发生过 clamped / sunken / blackened / squeezed 后保持 `Degraded`，只有 `Reset` 才清降级位；Reset 不清累计统计（eventTotal 等保留）。
7. 阈值边界：凹陷判定为严格小于（半径恰等于 肋数×8 不凹陷）；发黑判定为严格大于 120（120 分钟不发黑）；挤压判定为严格大于 90（90 卷不挤压）。

### 5.3 认知成本

- 每包三件套：Model（Spec / State / Event / Mark / Stage）、Host（迁移器）、Stats（只读累计）；上手主线只有一条「事件进、快照出」。
- Stats 中 `failedCount` 在包 C 恒为 0（见 §8 观察项），是对齐三包统计契约的保留字段位，不是漏实现；`rejectedCount` 口径为空态 / Failed 下被挡回的动作，与钳制、特征计数互不重叠。
- 同包内裸引用 Model 类型无需显式 import；跨包引用本包符号须走全限定名。Host 私有 companion 只放阈值常量，不嵌套类型；伴生对象只放 `val Empty`。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：48 条 `@Test`（16 + 17 + 15）未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理独立重算每条判据。断言中的参考值（0.10833 聚顶 / 0.51 沉着 / 0.36667 顺手、满配饱和 1.0、包 C 下限 0.06）为参考实现口径，不作单测通过凭证。
- S7 可见性 / S8 符号出处与包归属机检：依赖全仓 glob，本地未复跑，随 CI 全量 lint 确认。
- 壳层接线：三包公开状态机暂无生产调用方，地图 / 阅读页对应控件尚未接线，不在本单。
- 未执行任何 git 写操作：未 add / commit / push / stash / checkout / restore。

## 7. 交接

- 待壳层接线：`ShelftholusHost` / `InkviridianHost` / `ReadingscriniumHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为圆顶饰域、铬绿色域、卷轴匣域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫。
- 同名类型口径：3.3 符号层已确认本单简单类型在 core/host 其他包与 app/src 无同名；后续若两路口径需要合并，应按 FQN 核对，本单未改任何既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。

## 8. 新发现问题

- 观察项（待裁）：`check-orphan-entries.py` 默认扫描根不含 `core/host` 新子目录，本单三包公开符号零外部引用也不会被闸报出；是否在闸配置补 host 根目录，交主控裁决。
- 观察项（已入队）：readingscrinium 两个入参均为 Int，契约事件集不存在非有限浮点入口，`Failed` 分支与 `failedCount` 字段保留但公开事件不可达，`failedCount` 恒 0；待后续若扩展 Float 入参，再接对应触发路径，当前不补死代码分支。
- 观察项（已处置）：包 A 在肋数未设前由 `ribsKnown` 守卫，避免默认肋数 4 被凹陷闸门误判；包 B 时长事件、包 C 卷轴数事件在首字段未设前一律拒入，该边界已写入 Host KDoc 与 `ribs before radius are rejected` 等测试，复核无遗漏。
- 观察项（已处置）：全仓并发负载下 kotlin-syntax-lint 全量脚本 rc=124 超时可复现，本单按既有约定降级为逐文件 S1/S2/S4 复核，S7/S8 留待 CI；未在本地谎报全量 PASS。

## 9. 回执

域: core/host/{shelftholus,inkviridian,readingscrinium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W535 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 0
