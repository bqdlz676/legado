# 写码批单 W-551 · shelfstylobate / inkdutchpink / readingcoenatio

- 分支：wip/q549-q553-20261129
- 日期：2026-12-07
- 性质：重写单（上一轮同名文件被并行线 git clean 清掉，本轮整包覆盖重写）
- 域：core/host/{shelfstylobate,inkdutchpink,readingcoenatio}

## 1. 范围

新建/重写 12 个纯 JVM 文件（三包 × Model/Host/Stats/Test）：

- 包 A `core/src/main/java/io/legado/app/core/host/shelfstylobate/`
  - `ShelfstylobateModel.kt`（72 行）/ `ShelfstylobateHost.kt`（146 行）/ `ShelfstylobateStats.kt`（66 行）
  - 测试 `core/src/test/java/io/legado/app/core/host/shelfstylobate/ShelfstylobateHostTest.kt`（174 行，16 条 @Test）
- 包 B `core/src/main/java/io/legado/app/core/host/inkdutchpink/`
  - `InkdutchpinkModel.kt`（72 行）/ `InkdutchpinkHost.kt`（148 行）/ `InkdutchpinkStats.kt`（66 行）
  - 测试 `core/src/test/java/io/legado/app/core/host/inkdutchpink/InkdutchpinkHostTest.kt`（182 行，17 条 @Test）
- 包 C `core/src/main/java/io/legado/app/core/host/readingcoenatio/`
  - `ReadingcoenatioModel.kt`（72 行）/ `ReadingcoenatioHost.kt`（139 行）/ `ReadingcoenatioStats.kt`（66 行）
  - 测试 `core/src/test/java/io/legado/app/core/host/readingcoenatio/ReadingcoenatioHostTest.kt`（169 行，16 条 @Test）

合计 12 件，物理行 1372，@Test 49 条；判废 0，对照组 0。

依赖口径：仅 Kotlin 标准库 + org.junit；禁 android/androidx/java.io/java.nio/系统时钟；三包互不 import。

## 2. 契约（判据 ↔ 文件:行）

### 包 A · 柱座台（stylobate）

| 判据 | 实现位置 |
| --- | --- |
| ① deckDepthMm 钳到 [50,1200]，越界计 clamped | `ShelfstylobateHost.kt:64`（onSetDepth，coerceIn） |
| ② stepCount 钳到 [1,5]，越界计 clamped | `ShelfstylobateHost.kt:84`（onSetSteps，coerceIn） |
| ③ levelness = min(1, depth/1200*0.55 + steps/5*0.45)，钳 [0,1] | `ShelfstylobateHost.kt:126-127` |
| ④ stepCount < 2 判沉降，计 subsided | `ShelfstylobateHost.kt:75`、`:95` |
| ⑤ 同 depth+steps 幂等，计 idempotent | `ShelfstylobateHost.kt:66`、`:86` |
| ⑥ 四态 Ready/Degraded/Empty/Failed | `ShelfstylobateHost.kt:130-135`（refreshStage） |
| Model：`StylobateSpec(deckDepthMm, stepCount)` | `ShelfstylobateModel.kt:34` |
| Model：`StylobateState(spec, levelness, subsided)` | `ShelfstylobateModel.kt:46` |
| 事件 `SetDepth`/`SetSteps`/`Reset` | `ShelfstylobateModel.kt` sealed interface StylobateEvent |
| Stats：`snapshot(): Map<String,Int>` + `companion val Empty` | `ShelfstylobateStats.kt:17`、companion `:26` |

### 包 B · 荷兰粉（dutch pink）

| 判据 | 实现位置 |
| --- | --- |
| ① madderBase 钳到 [0,1]，越界计 clamped | `InkdutchpinkHost.kt:63`（onSetBase） |
| ② chalkLoad 钳到 [0,1]，越界计 clamped | `InkdutchpinkHost.kt:86`（onSetChalk） |
| ③ warmth = min(1, base*0.7 + (1-chalk)*0.3)，钳 [0,1] | `InkdutchpinkHost.kt:128-129` |
| ④ chalkLoad > 0.8 判泛碱，计 chalky | `InkdutchpinkHost.kt:30`（阈值）、`:74`、`:97` |
| ⑤ 同 base+chalk 幂等，计 idempotent | `InkdutchpinkHost.kt:65`、`:88` |
| ⑥ 四态 Ready/Degraded/Empty/Failed | `InkdutchpinkHost.kt:132`（refreshStage） |
| Model：`DutchpinkSpec(madderBase, chalkLoad)` | `InkdutchpinkModel.kt:34` |
| Model：`DutchpinkState(spec, warmth, chalky)` | `InkdutchpinkModel.kt:46` |
| 事件 `SetBase`/`SetChalk`/`Reset` | `InkdutchpinkModel.kt` sealed interface DutchpinkEvent |
| Stats：`snapshot()` + `companion val Empty` | `InkdutchpinkStats.kt:17`、companion |

### 包 C · 共读厅（coenatio）

| 判据 | 实现位置 |
| --- | --- |
| ① readers 钳到 [2,24]，越界计 clamped | `ReadingcoenatioHost.kt:62`（onSetReaders） |
| ② beatInterval 钳到 [1,30]，越界计 clamped | `ReadingcoenatioHost.kt:82`（onSetBeat） |
| ③ smoothness = min(1, readers/24*0.35 + beat/30*0.65)，钳 [0,1] | `ReadingcoenatioHost.kt:119-120` |
| ④ beatInterval < 3 判抢读，计 jostling | `ReadingcoenatioHost.kt:32`（阈值）、`:73`、`:93` |
| ⑤ 同 readers+beat 幂等，计 idempotent | `ReadingcoenatioHost.kt:64`、`:84` |
| ⑥ 四态 Ready/Degraded/Empty/Failed | `ReadingcoenatioHost.kt:123`（refreshStage） |
| Model：`CoenatioSpec(readers, beatInterval)` | `ReadingcoenatioModel.kt:34` |
| Model：`CoenatioState(spec, smoothness, jostling)` | `ReadingcoenatioModel.kt:46` |
| 事件 `SetReaders`/`SetBeat`/`Reset` | `ReadingcoenatioModel.kt` sealed interface CoenatioEvent |
| Stats：`snapshot()` + `companion val Empty` | `ReadingcoenatioStats.kt:17`、companion |

红线自检：Stats 均为 data class，未手写 copy/equals/hashCode/toString；companion 只放 `val Empty`；测试内 `XxxEvent.Reset` 不带括号；未使用 minByOrNull；Float 字面量全部 `f` 后缀，无 Float/Double 混算。

## 3. 五层查重（命令 + 输出）

### L1 文件路径查重

命令：`find core app -name "<basename>.kt"`（12 个 basename 逐个）

输出：12 个 basename 仅落在本单三目录；复查 `core/host/shelfstylobate2/` 同名残留目录当前为空。

### L2 顶层类型名跨包查重

命令：`grep -rl "\b<类型>\b" core/src/main/java/io/legado/app/core/host --include=*.kt | grep -vE "shelfstylobate/|inkdutchpink/|readingcoenatio/" | wc -l`

输出：`StylobateSpec/StylobateState/DutchpinkSpec/DutchpinkState/CoenatioSpec/CoenatioState/StylobateEvent/DutchpinkEvent/CoenatioEvent` 外部包文件数均为 `0`。

### L3 事件成员名查重

命令：`grep -rl "data class <成员>\b" core/src/main/java/io/legado/app/core/host --include=*.kt | 外部过滤 | wc -l`

输出：`SetChalk/SetReaders/SetBeat` 外部声明 `0`；`SetDepth/SetSteps/SetBase` 外部虽有同名，但逐条 `-B3` 复核均为各包自己的 sealed interface 嵌套成员（如 `BookembossEvent.SetDepth`），非顶层声明，Kotlin 按外层接口区分，不构成冲突。

### L4 跨包 import 查重

命令：`grep -h "^import" <12 件> | sort -u`

输出：仅本包自引用 import + `org.junit.Test` / `org.junit.Assert.*`；无其他 host 子包、无 android/androidx、无 java.io/java.nio。

### L5 快照键名查重

命令：`grep -rl "\"<键>\" to" core/src/main/java/io/legado/app/core/host --include=*.kt | 外部过滤 | wc -l`

输出：专属键 `subsided/chalky/jostling` 外部 Stats 均为 `0`；通用键 `events/clamped/idempotent` 为三包同口径契约键，跨包复用属约定口径。

## 4. 四闸末行（目录级口径，全仓口径留 CI）

闸① 纯净度 `check-core-purity.py`（三主目录逐目录扫，rc=0）：

```
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖   # shelfstylobate
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖   # inkdutchpink
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖   # readingcoenatio
```

闸② 语法 S1/S2/S4（自写脚本 `/tmp/w551_lint.py`，只扫本单 12 件；主脚本 kotlin-syntax-lint 未跑）：

```
✓ W551 自写扫描：12 个 .kt 通过 S1/S2/S4（目录级口径，全仓口径留 CI）
W551-LINT: PASS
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
- 次字段未设时以区间下限作哨兵参与公式，但 Empty 判定只看主字段（depth/base/readers），哨兵值不会把阶段抬出 Empty；幂等判定要求主次字段双齐全，避免半成品配对被误记幂等。

### 反例边界（≥3）

- 非有限浮点：A/B 的 Float 通道先 `isFinite()` 兜底，NaN/Inf 进 Failed 并带 reason；C 通道全 Int，无此路径，Failed 枚举成员预留不发出。
- 阈值边界：`chalkLoad == 0.8f` 不判泛碱（严格大于）；`beatInterval == 3` 不判抢读（严格小于）；测试各立一条边界用例固定口径。
- 幂等边界：单字段先到、另一字段缺失时，重复同值不计幂等；只有双字段齐全且本字段同值才计 idempotent。
- 钳制计数边界：一次成功路径内同一字段只记一次 clamped；Reset 不清 clamped 累计；越界与区间内输入混发时累计只增不减。
- 公式上下限：结果先 `minOf(1f, raw)` 再 `coerceIn(0f, 1f)`，输入已钳非负，不会产出负权重组合的负值。

### 认知成本

- 命名双轨：文件/Host/Stats 用包名前缀（Shelfstylobate/Inkdutchpink/Readingcoenatio），Model 内层类型用短词根（Stylobate/Dutchpink/Coenatio），与既有 569 个 host 包惯例一致；接手者需知道「短词根类型定义在长前缀文件内」。
- 内部 `everClamped/everSubsided/everChalky/everJostling` 是本轮会话标志，与 Stats 历史累计口径不同，字段名与 KDoc 已区分。
- Result/Mark/Stage 三件套与既有 host 包同构，未加额外抽象层；无跨层继承、无反射入口。

## 6. 未验证项

- 编译 + 单测未在本地跑（禁本地编译，不跑 gradlew/gradle/javac/kotlinc），待 green-next 云端 CI 出结果。
- 生产侧接线调用方尚未接入；孤儿闸为目录级口径，声明收集为 0，接线后需复扫全仓引用。

## 7. 交接

- 备份：三包 4 件/包已 `cp -r` 到 `/home/user/host-backup/<包名>/`，本报告同份复制到 `/home/user/host-backup/`。
- 下一棒：壳层接线时订阅三包 `stage()`/`state()`/`stats().snapshot()`；CI 绿后补一次全仓孤儿复扫与单测结果回填。
- 避让域：core/host 其他子包、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main、app/src/test 均未改动。

## 8. 新发现问题

- [观察] 并行线清理过程中曾见 `core/host/shelfstylobate2/` 同名目录残留；本轮复查磁盘已空，建议 CI 后复扫空目录与残留未跟踪件。
- [观察] 既有 30 余包 sealed 嵌套事件同样使用 `SetDepth` 成员名；靠外层 sealed interface 区分不构成冲突，但 IDE 按名检索会混，后续新包事件成员名宜带词根。
- [提示] 本三包生产侧尚无调用方（host 层待壳层接线），静态孤儿闸目录级口径下扫描声明为 0；接线完成后必须复扫 `check-orphan-entries.py` 全仓口径。
- [提示] A/B 的 Failed 路径由非有限浮点触发；C 全 Int 输入，Failed 成员预留未发出，若后续 C 增补浮点参数，需补同款 `isFinite()` 兜底。

---

域: core/host/{shelfstylobate,inkdutchpink,readingcoenatio}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W551 | 新建 12 | 测试 49 条 | 判废 0 | 对照组 0
