# 写码批单 W-555 · shelfpediment / inkalizarin / readingchartarium

- 分支：wip/q549-q553-20261129
- 日期：2026-12-07
- 性质：新建单（三包在 `git ls-files` 零跟踪，本轮整包新写）
- 域：core/host/{shelfpediment,inkalizarin,readingchartarium}

## 1. 范围

新建 12 个纯 JVM 文件（三包 × Model/Host/Stats/Test）：

- 包 A `core/src/main/java/io/legado/app/core/host/shelfpediment/`
  - `ShelfpedimentModel.kt`（72 行）/ `ShelfpedimentHost.kt`（147 行）/ `ShelfpedimentStats.kt`（66 行）
  - 测试 `core/src/test/java/io/legado/app/core/host/shelfpediment/ShelfpedimentHostTest.kt`（185 行，17 条 @Test）
- 包 B `core/src/main/java/io/legado/app/core/host/inkalizarin/`
  - `InkalizarinModel.kt`（72 行）/ `InkalizarinHost.kt`（148 行）/ `InkalizarinStats.kt`（66 行）
  - 测试 `core/src/test/java/io/legado/app/core/host/inkalizarin/InkalizarinHostTest.kt`（195 行，18 条 @Test）
- 包 C `core/src/main/java/io/legado/app/core/host/readingchartarium/`
  - `ReadingchartariumModel.kt`（72 行）/ `ReadingchartariumHost.kt`（140 行）/ `ReadingchartariumStats.kt`（66 行）
  - 测试 `core/src/test/java/io/legado/app/core/host/readingchartarium/ReadingchartariumHostTest.kt`（182 行，17 条 @Test）

合计 12 件，物理行 1411，@Test 52 条；判废 0，对照组 0。

依赖口径：仅 Kotlin 标准库 + org.junit；禁 android/androidx/java.io/java.nio/系统时钟；三包互不 import，亦未 import core/host 其他包。

## 2. 契约（判据 ↔ 文件:行）

### 包 A · 山花楣（pediment）

| 判据 | 实现位置 |
| --- | --- |
| ① tympanumHeightMm 钳到 [50,900]，越界计 clamped | `ShelfpedimentHost.kt:65`（onSetHeight，coerceIn） |
| ② pitchDeg 钳到 [5,60]，越界计 clamped | `ShelfpedimentHost.kt:85`（onSetPitch，coerceIn） |
| ③ poise = min(1, height/900*0.4 + pitch/60*0.6)，钳 [0,1] | `ShelfpedimentHost.kt:126-128` |
| ④ pitchDeg < 10 判压塌，计 crushed | `ShelfpedimentHost.kt:32`（阈值）、`:76`、`:96` |
| ⑤ 同 height+pitch 幂等，计 idempotent | `ShelfpedimentHost.kt:67`、`:87` |
| ⑥ 四态 Ready/Degraded/Empty/Failed | `ShelfpedimentHost.kt:131-134`（refreshStage） |
| Model：`PedimentSpec(tympanumHeightMm, pitchDeg)` | `ShelfpedimentModel.kt:34` |
| Model：`PedimentState(spec, poise, crushed)` | `ShelfpedimentModel.kt:46` |
| 事件 `SetHeight`/`SetPitch`/`Reset` | `ShelfpedimentModel.kt:58` sealed interface PedimentEvent；`:61`/`:66`/`:71` |
| Stats：`snapshot(): Map<String,Int>` + `companion val Empty` | `ShelfpedimentStats.kt:28`、companion `:24` |

### 包 B · 茜素红（alizarin）

| 判据 | 实现位置 |
| --- | --- |
| ① rootStrength 钳到 [0,1]，越界计 clamped | `InkalizarinHost.kt:63`（onSetRoot，coerceIn） |
| ② alumRatio 钳到 [0,1]，越界计 clamped | `InkalizarinHost.kt:86`（onSetAlum，coerceIn） |
| ③ fastness = min(1, root*0.65 + alum*0.35)，钳 [0,1] | `InkalizarinHost.kt:127-129` |
| ④ alumRatio > 0.75 判泛紫，计 purpling | `InkalizarinHost.kt:30`（阈值）、`:74`、`:97` |
| ⑤ 同 root+alum 幂等，计 idempotent | `InkalizarinHost.kt:65`、`:88` |
| ⑥ 四态 Ready/Degraded/Empty/Failed | `InkalizarinHost.kt:132-135`（refreshStage） |
| Model：`AlizarinSpec(rootStrength, alumRatio)` | `InkalizarinModel.kt:34` |
| Model：`AlizarinState(spec, fastness, purpling)` | `InkalizarinModel.kt:46` |
| 事件 `SetRoot`/`SetAlum`/`Reset` | `InkalizarinModel.kt:58` sealed interface AlizarinEvent；`:61`/`:66`/`:71` |
| Stats：`snapshot()` + `companion val Empty` | `InkalizarinStats.kt:28`、companion `:24` |

### 包 C · 典籍厅（chartarium）

| 判据 | 实现位置 |
| --- | --- |
| ① shelfRows 钳到 [1,80]，越界计 clamped | `ReadingchartariumHost.kt:61`（onSetRows，coerceIn） |
| ② readingSlots 钳到 [0,30]，越界计 clamped | `ReadingchartariumHost.kt:81`（onSetSlots，coerceIn） |
| ③ efficiency = min(1, rows/80*0.45 + slots/30*0.55)，钳 [0,1] | `ReadingchartariumHost.kt:119-121` |
| ④ readingSlots < shelfRows/4 判堆压，计 piled | `ReadingchartariumHost.kt:72`、`:92`（Int 整除） |
| ⑤ 同 rows+slots 幂等，计 idempotent | `ReadingchartariumHost.kt:63`、`:83` |
| ⑥ 四态 Ready/Degraded/Empty/Failed | `ReadingchartariumHost.kt:124-127`（refreshStage） |
| Model：`ChartariumSpec(shelfRows, readingSlots)` | `ReadingchartariumModel.kt:34` |
| Model：`ChartariumState(spec, efficiency, piled)` | `ReadingchartariumModel.kt:46` |
| 事件 `SetRows`/`SetSlots`/`Reset` | `ReadingchartariumModel.kt:58` sealed interface ChartariumEvent；`:61`/`:66`/`:71` |
| Stats：`snapshot()` + `companion val Empty` | `ReadingchartariumStats.kt:28`、companion `:24` |

红线自检：Stats 均为 data class，未手写 copy/equals/hashCode/toString；companion 只放 `val Empty`；测试内 `XxxEvent.Reset` 不带括号；未使用 minByOrNull；Float 字面量全部 `f` 后缀，无 Float/Double 混算；无 `@Ignore`、无占位断言。

## 3. 五层查重（命令 + 输出）

### L1 文件路径查重

命令：`os.walk("core/src"/"app/src")` 单次遍历，按 12 个 basename 归集（脚本 `/tmp/w555_l1.py`；`find` 在并行线 IO 争用下过慢，改单次遍历同口径）。

输出：12 个 basename 各命中本单 1 件、外部 0 件，无同名残留。

### L2 顶层类型名跨包查重

命令：`grep -rl "\b<类型>\b" core/src/main/java/io/legado/app/core/host --include=*.kt | grep -vE "shelfpediment/|inkalizarin/|readingchartarium/" | wc -l`

输出：`PedimentSpec/State/Event/Stage/Mark/Result`、`AlizarinSpec/State/Event/Stage/Mark/Result`、`ChartariumSpec/State/Event/Stage/Mark/Result` 共 18 个类型，外部包文件数均为 `0`。

### L3 事件成员名查重

命令：`grep -rl "data class <成员>\b|data object <成员>\b" core/src/main/java/io/legado/app/core/host --include=*.kt | 外部过滤`

输出：`SetRoot` 外部声明 `0`；`SetHeight/SetPitch/SetAlum/SetRows/SetSlots` 外部虽有同名，但逐条 `-B2` 复核均为各包自己的 sealed interface 嵌套成员（如 `ReadingbelvedereEvent.SetHeight`、`InkcochinealEvent.SetAlum`、`TympanumEvent.SetRows`），非顶层声明，Kotlin 按外层接口区分，不构成冲突。

### L4 跨包 import 查重

命令：`grep -h "^import" <12 件> | sort -u`

输出：仅本包自引用 import + `org.junit.Test` / `org.junit.Assert.*`；无其他 host 子包、无 android/androidx、无 java.io/java.nio。主路径三件（Model/Host/Stats）无任何 import。

### L5 快照键名查重

命令：`grep -rl "\"<键>\" to" core/src/main/java/io/legado/app/core/host --include=*.kt | 外部过滤 | wc -l`

输出：专属键 `crushed/purpling/piled` 外部 Stats 均为 `0`；通用键 `events/clamped/idempotent` 为三包同口径契约键（全仓 26/18/6 件 Stats 复用），跨包复用属约定口径。

## 4. 四闸末行（目录级口径，全仓口径留 CI）

闸① 纯净度 `check-core-purity.py`（三主目录逐目录扫，rc=0）：

```
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖   # shelfpediment
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖   # inkalizarin
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖   # readingchartarium
```

闸② 语法 S1/S2/S4（自写脚本 `/tmp/w555_lint.py`，只扫本单 12 件；主脚本 kotlin-syntax-lint 未跑）：

```
✓ W555 自写扫描：12 个 .kt 通过 S1/S2/S4（目录级口径，全仓口径留 CI）
W555-LINT: PASS
```

闸③ 孤儿公开入口 `check-orphan-entries.py --roots <三主目录>`（rc=0）：

```
ORPHAN-ENTRIES: PASS（扫描声明 0 个，孤儿 0）
```

闸④ 行预算 `check-line-budget.py <12 文件>`（只报不拦）：

```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```

## 5. 二阶三阶影响 · 反例边界 · 认知成本

### 二阶/三阶影响

- 三包对外只暴露 `accept/state/stats/stage` 四个入口，内部可变字段全部 private；后续壳层接线只需订阅 `state()`/`stage()`/`stats().snapshot()`，不触及内部状态。二阶影响：壳层无法绕过状态机就地改快照；三阶影响：事件封闭集合后续可直接序列化落盘，不依赖宿主可变态。
- 统计与判定分离：Recorder 只累计、不参与迁移。二阶影响：壳层不能靠改统计数字反推 Ready/Degraded；三阶影响：后续同 host 层新包沿用同一 Recorder 模式时口径天然一致。
- Reset 清空本轮会话 degraded 标志（ever*）但不清累计计数。二阶影响：一轮作废配置不会拉低历史打点；三阶影响：ever* 布尔与 `stats().clamped` 是两套口径（本轮会话 vs 历史累计），KDoc 已注明，后续接线者不得把 ever* 当累计值上报。
- 次字段未设时以区间下限作哨兵参与公式，但 Empty 判定只看主字段（height/root/rows），哨兵值不会把阶段抬出 Empty；幂等判定要求主次字段双齐全，避免半成品配对被误记幂等。

### 反例边界（≥3）

- 非有限浮点：A/B 的 Float 通道先 `isFinite()` 兜底，NaN/Inf 进 Failed 并带 reason；C 通道全 Int，无此路径，Failed 枚举成员预留不发出。
- 阈值边界：`pitchDeg == 10` 不判压塌（严格小于）；`alumRatio == 0.75f` 不判泛紫（严格大于）；`readingSlots == shelfRows/4` 不判堆压（严格小于）；测试各立一条边界用例固定口径。
- 幂等边界：单字段先到、另一字段缺失时，重复同值不计幂等；只有双字段齐全且本字段同值才计 idempotent。
- 钳制计数边界：一次成功路径内同一字段只记一次 clamped；Reset 不清 clamped 累计；越界与区间内输入混发时累计只增不减。
- 公式上下限：结果先 `minOf(1f, raw)` 再 `coerceIn(0f, 1f)`，输入已钳非负，不会产出负权重组合的负值。
- C 整除边界：`shelfRows / 4` 走 Int 整除（如 rows=7 得 1）；rows ∈ [1,3] 时商为 0，阅案位非负，此区间内不会判堆压，属整除口径的固有边界，非缺陷。

### 认知成本

- 命名双轨：文件/Host/Stats 用包名前缀（Shelfpediment/Inkalizarin/Readingchartarium），Model 内层类型用短词根（Pediment/Alizarin/Chartarium），与既有 540+ host 包惯例一致；接手者需知道「短词根类型定义在长前缀文件内」。
- 内部 `everClamped/everCrushed/everPurpling/everPiled` 是本轮会话标志，与 Stats 历史累计口径不同，字段名与 KDoc 已区分。
- Result/Mark/Stage 三件套与既有 host 包同构，未加额外抽象层；无跨层继承、无反射入口。

## 6. 未验证项

- 编译 + 单测未在本地跑（禁本地编译，不跑 gradlew/gradle/javac/kotlinc），待 green-next 云端 CI 出结果。
- 生产侧接线调用方尚未接入；孤儿闸为目录级口径，声明收集为 0，接线后需复扫全仓引用。

## 7. 交接

- 备份：三包 4 件/包已 `cp -r` 到 `/home/user/host-backup/<包名>/`（测试件在 `test/` 子目录），本报告同份复制到 `/home/user/host-backup/`。
- 下一棒：壳层接线时订阅三包 `stage()`/`state()`/`stats().snapshot()`；CI 绿后补一次全仓孤儿复扫与单测结果回填。
- 避让域：core/host 其他子包、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main、app/src/test 均未改动。

## 8. 新发现问题

- [观察] 既有 30 余包 sealed 嵌套事件同样使用 `SetHeight/SetAlum/SetRows` 等成员名；靠外层 sealed interface 区分不构成冲突，但 IDE 按名检索会混，后续新包事件成员名宜带词根。
- [提示] 本三包生产侧尚无调用方（host 层待壳层接线），静态孤儿闸目录级口径下扫描声明为 0；接线完成后必须复扫 `check-orphan-entries.py` 全仓口径。
- [提示] A/B 的 Failed 路径由非有限浮点触发；C 全 Int 输入，Failed 成员预留未发出，若后续 C 增补浮点参数，需补同款 `isFinite()` 兜底。
- [提示] 并行线在同一工作区跑 git 操作，未跟踪文件有被 `git clean` 清掉的风险；本轮每写完一包已即时备份到 `/home/user/host-backup/<包名>/`（主件在包根、测试件在 `test/` 子目录），恢复时按此对位回填即可。

---

域: core/host/{shelfpediment,inkalizarin,readingchartarium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W555 | 新建 12 | 测试 52 条 | 判废 0 | 对照组 0
