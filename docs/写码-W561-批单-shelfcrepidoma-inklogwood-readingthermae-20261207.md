# 写码批单 W-561 · shelfcrepidoma / inklogwood / readingthermae

- 分支：wip/q549-q553-20261129
- 日期：2026-12-07
- 性质：新建单（三包 12 件纯 JVM，未跟踪，写完即备份）
- 域：core/host/{shelfcrepidoma,inklogwood,readingthermae}

## 1. 范围

新建 12 个纯 JVM 文件（三包 × Model/Host/Stats/Test）：

- 包 A `core/src/main/java/io/legado/app/core/host/shelfcrepidoma/`
  - `ShelfcrepidomaModel.kt`（72 行）/ `ShelfcrepidomaHost.kt`（147 行）/ `ShelfcrepidomaStats.kt`（66 行）
  - 测试 `core/src/test/java/io/legado/app/core/host/shelfcrepidoma/ShelfcrepidomaHostTest.kt`（193 行，18 条 @Test）
- 包 B `core/src/main/java/io/legado/app/core/host/inklogwood/`
  - `InklogwoodModel.kt`（72 行）/ `InklogwoodHost.kt`（147 行）/ `InklogwoodStats.kt`（66 行）
  - 测试 `core/src/test/java/io/legado/app/core/host/inklogwood/InklogwoodHostTest.kt`（205 行，19 条 @Test）
- 包 C `core/src/main/java/io/legado/app/core/host/readingthermae/`
  - `ReadingthermaeModel.kt`（72 行）/ `ReadingthermaeHost.kt`（139 行）/ `ReadingthermaeStats.kt`（66 行）
  - 测试 `core/src/test/java/io/legado/app/core/host/readingthermae/ReadingthermaeHostTest.kt`（192 行，18 条 @Test）

合计 12 件，物理行 1437，@Test 55 条；判废 0，对照组 0。

依赖口径：仅 Kotlin 标准库 + org.junit；禁 android/androidx/java.io/java.nio/系统时钟；三包互不 import。

## 2. 契约（判据 ↔ 文件:行）

### 包 A · 台基石阶（crepidoma）

- ① steps 钳到 [1,9]，越界计 clamped：`ShelfcrepidomaHost.kt:64`（onSetSteps，coerceIn）
- ② totalHeightMm 钳到 [80,1600]，越界计 clamped：`ShelfcrepidomaHost.kt:84`（onSetHeight，coerceIn）
- ③ stepperMm = totalHeightMm / steps（整数除法），steadiness = min(1, 160/stepperMm)，钳 [0,1]：`ShelfcrepidomaHost.kt:114`（effectiveStepper 整数除法）、`:126-128`（steadiness）
- ④ stepperMm > 220 判过陡，计 steep：`ShelfcrepidomaHost.kt:33`（阈值）、`:75`、`:95`
- ⑤ 同 steps+height 幂等，计 idempotent：`ShelfcrepidomaHost.kt:66`、`:86`
- ⑥ 四态 Ready/Degraded/Empty/Failed：`ShelfcrepidomaHost.kt:131`（refreshStage）
- Model：`CrepidomaSpec(steps, totalHeightMm)`：`ShelfcrepidomaModel.kt:34`
- Model：`CrepidomaState(spec, steadiness, steep)`：`ShelfcrepidomaModel.kt:46`
- 事件 `SetSteps`/`SetHeight`/`Reset`：`ShelfcrepidomaModel.kt` sealed interface CrepidomaEvent
- Stats：`snapshot(): Map<String,Int>` + `companion val Empty`：`ShelfcrepidomaStats.kt:28`、companion `:24`

### 包 B · 苏木黑（logwood）

- ① steeps 钳到 [0,12]，越界计 clamped：`InklogwoodHost.kt:62`（onSetSteeps，coerceIn）
- ② ironMordant 钳到 [0,1]，越界计 clamped：`InklogwoodHost.kt:85`（onSetIron，coerceIn）
- ③ depth = min(1, steeps/12*0.65 + iron*0.35)，钳 [0,1]：`InklogwoodHost.kt:126-128`（depth）
- ④ ironMordant > 0.7 判偏灰，计 greying：`InklogwoodHost.kt:32`（阈值）、`:73`、`:96`
- ⑤ 同 steeps+iron 幂等，计 idempotent：`InklogwoodHost.kt:64`、`:87`
- ⑥ 四态 Ready/Degraded/Empty/Failed：`InklogwoodHost.kt:131`（refreshStage）
- Model：`LogwoodSpec(steeps, ironMordant)`：`InklogwoodModel.kt:34`
- Model：`LogwoodState(spec, depth, greying)`：`InklogwoodModel.kt:46`
- 事件 `SetSteeps`/`SetIron`/`Reset`：`InklogwoodModel.kt` sealed interface LogwoodEvent
- Stats：`snapshot()` + `companion val Empty`：`InklogwoodStats.kt:28`、companion `:24`

### 包 C · 浴场读室（thermae）

- ① waterTempC 钳到 [10,60]，越界计 clamped：`ReadingthermaeHost.kt:62`（onSetTemp，coerceIn）
- ② pools 钳到 [1,5]，越界计 clamped：`ReadingthermaeHost.kt:82`（onSetPools，coerceIn）
- ③ comfort = min(1, (60-temp)/50*0.55 + pools/5*0.45)，钳 [0,1]：`ReadingthermaeHost.kt:118-120`（comfort）
- ④ waterTempC > 45 判闷浊，计 stuffy：`ReadingthermaeHost.kt:32`（阈值）、`:73`、`:93`
- ⑤ 同 temp+pools 幂等，计 idempotent：`ReadingthermaeHost.kt:64`、`:84`
- ⑥ 四态 Ready/Degraded/Empty/Failed：`ReadingthermaeHost.kt:123`（refreshStage）
- Model：`ThermaeSpec(waterTempC, pools)`：`ReadingthermaeModel.kt:34`
- Model：`ThermaeState(spec, comfort, stuffy)`：`ReadingthermaeModel.kt:46`
- 事件 `SetTemp`/`SetPools`/`Reset`：`ReadingthermaeModel.kt` sealed interface ThermaeEvent
- Stats：`snapshot()` + `companion val Empty`：`ReadingthermaeStats.kt:28`、companion `:24`

红线自检：Stats 均为 data class，未手写 copy/equals/hashCode/toString；Stats companion 只放 `val Empty`；测试内 `XxxEvent.Reset` 不带括号；未使用 minByOrNull；Float 字面量全部 `f` 后缀，无 Float/Double 混算；无 @Ignore、无占位恒真断言。

## 3. 五层查重（命令 + 输出）

### L1 文件路径查重

命令：`ls core/src/main/java/io/legado/app/core/host/ | grep -iE "crepidoma|logwood|thermae"`，测试树同口径；12 个 basename 逐个在 `core/src` 内核对。

输出：main 树仅 `inklogwood/ readingthermae/ shelfcrepidoma/` 三个目录命中；test 树同三目录；12 个 basename 各自只落在本单目录，无同名残留。

### L2 顶层类型名跨包查重

命令：`grep -rlE "\b(Crepidoma|Logwood|Thermae)(Spec|State|Stage|Mark|Result|Event)\b" core/src/main/java/io/legado/app/core/host --include=*.kt`

输出：命中 6 件，全部为本单三包自身的 Host/Model；外部包文件数 `0`。

### L3 事件成员名查重

命令：`grep -rnE "data class (SetSteps|SetHeight|SetSteeps|SetIron|SetTemp|SetPools)\b" core/src/main/java/io/legado/app/core/host --include=*.kt`

输出：`SetSteeps`/`SetPools` 外部声明 `0`；`SetSteps`/`SetHeight`/`SetIron`/`SetTemp` 外部虽有同名，但逐条复核均为各包自己 sealed interface 的嵌套成员（如 `ShelfvoluteEvent.SetHeight`、`InkumberEvent.SetIron`），按外层接口区分，不构成顶层冲突。

### L4 跨包 import 查重

命令：`grep -h "^import" <12 件> | sort -u`

输出：仅本包自引用 import + `org.junit.Test` / `org.junit.Assert.*`；无其他 host 子包、无 android/androidx、无 java.io/java.nio；跨包 host import 计数 `0`。

### L5 快照键名查重

命令：`grep -rl "\"<键>\" to" core/src/main/java/io/legado/app/core/host --include=*.kt | 外部过滤 | wc -l`

输出：专属键 `steep/greying/stuffy` 外部 Stats 均为 `0`；通用键 `events/clamped/idempotent` 为三包同口径契约键，跨包复用属约定口径。

## 4. 四闸末行（目录级口径，全仓口径留 CI）

闸① 纯净度 `check-core-purity.py`（三主目录逐目录扫，rc=0）：

```
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖   # shelfcrepidoma
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖   # inklogwood
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖   # readingthermae
```

闸② 语法 S1/S2/S4（自写脚本 `/tmp/w561_lint.py`，只扫本单 12 件；主脚本 kotlin-syntax-lint 未跑）：

```
✓ W561 自写扫描：12 个 .kt 通过 S1/S2/S4（目录级口径，全仓口径留 CI）
W561-LINT: PASS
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
- 次字段未设时以区间下限作哨兵参与公式，但 Empty 判定只看主字段（steps/steeps/waterTempC），哨兵值不会把阶段抬出 Empty；幂等判定要求主次字段双齐全，避免半成品配对被误记幂等。

### 反例边界（≥3）

- 非有限浮点：包 B 的 Float 铁媒通道先 `isFinite()` 兜底，NaN/Inf 进 Failed 并带 reason；包 A/C 通道全 Int，无此路径，Failed 枚举成员预留不发出。
- 阈值边界：`stepperMm == 220` 不过陡（严格大于）；`ironMordant == 0.7f` 不偏灰；`waterTempC == 45` 不闷浊；测试各立一条边界用例固定口径。
- 幂等边界：单字段先到、另一字段缺失时，重复同值不计幂等；只有双字段齐全且本字段同值才计 idempotent，三包各有一条单字段重复用例。
- 钳制计数边界：一次成功路径内同一字段只记一次 clamped；Reset 不清 clamped 累计；越界与区间内输入混发时累计只增不减。
- 公式上下限：结果先 `minOf(1f, raw)` 再 `coerceIn(0f, 1f)`，输入已钳非负，不会产出负权重组合的负值；包 A 整数除法先于稳固度换算，单阶高度取整后入公式。

### 认知成本

- 命名双轨：文件/Host/Stats 用包名前缀（Shelfcrepidoma/Inklogwood/Readingthermae），Model 内层类型用短词根（Crepidoma/Logwood/Thermae），与既有 host 包惯例一致；接手者需知道「短词根类型定义在长前缀文件内」。
- 内部 `everClamped/everSteep/everGreying/everStuffy` 是本轮会话标志，与 Stats 历史累计口径不同，字段名与 KDoc 已区分。
- Result/Mark/Stage 三件套与既有 host 包同构，未加额外抽象层；无跨层继承、无反射入口。

## 6. 未验证项

- 编译 + 单测未在本地跑（禁本地编译，不跑 gradlew/gradle/javac/kotlinc），待 green-next 云端 CI 出结果。
- 生产侧接线调用方尚未接入；孤儿闸为目录级口径，声明收集为 0，接线后需复扫全仓引用。

## 7. 交接

- 备份：三包 4 件/包已 `cp -r` 到 `/home/user/host-backup/<包名>/`，本报告同份复制到 `/home/user/host-backup/`。
- 下一棒：壳层接线时订阅三包 `stage()`/`state()`/`stats().snapshot()`；CI 绿后补一次全仓孤儿复扫与单测结果回填。
- 避让域：core/host 其他子包、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main、app/src/test、.gitignore、docs/* 除本单报告均未改动；临时脚本在 /tmp。

## 8. 新发现问题

- [观察] 并行线在同一工作区高频 git 操作，`find` 全仓遍历明显变慢、`.git/index.lock` 长期占用；本轮查重改为目录级 ls/ripgrep 定点扫描，未跑无参数 `git status`，未删 index.lock，未跑任何 git 写命令。
- [观察] 既有 30 余包 sealed 嵌套事件同样使用 `SetHeight/SetTemp/SetIron/SetSteps` 成员名；靠外层 sealed interface 区分不构成冲突，但 IDE 按名检索会混，后续新包事件成员名宜带词根。
- [提示] 本三包生产侧尚无调用方（host 层待壳层接线），静态孤儿闸目录级口径下扫描声明为 0；接线完成后必须复扫 `check-orphan-entries.py` 全仓口径。
- [提示] 包 A/C 为全 Int 输入，Failed 路径预留未发出；包 B 的 Failed 由非有限铁媒触发。若后续 A/C 增补浮点参数，需补同款 `isFinite()` 兜底。
- [提示] 包 A 稳固度用整数除法后的单阶高度入公式；若后续改为浮点阶高，需同步修订边界用例与 KDoc 口径。

---

域: core/host/{shelfcrepidoma,inklogwood,readingthermae}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W561 | 新建 12 | 测试 55 条 | 判废 0 | 对照组 0
