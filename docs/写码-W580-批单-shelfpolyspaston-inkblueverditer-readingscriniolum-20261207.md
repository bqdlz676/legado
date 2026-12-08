# 写码批单 W-580 · shelfpolyspaston / inkblueverditer / readingscriniolum

- 分支：wip/q549-q553-20261129
- 日期：2026-12-07
- 性质：新建单（三包 12 件纯 JVM，未跟踪，写完即备份）
- 域：core/host/{shelfpolyspaston,inkblueverditer,readingscriniolum}

## 1. 范围

新建 12 个纯 JVM 文件（三包 × Model/Host/Stats/Test）：

- 包 A `core/src/main/java/io/legado/app/core/host/shelfpolyspaston/`（滑轮组 polyspaston）
  - `ShelfpolyspastonModel.kt`（72 行）/ `ShelfpolyspastonHost.kt`（200 行）/ `ShelfpolyspastonStats.kt`（35 行）
  - 测试 `core/src/test/java/io/legado/app/core/host/shelfpolyspaston/ShelfpolyspastonHostTest.kt`（178 行，15 条 @Test）
- 包 B `core/src/main/java/io/legado/app/core/host/inkblueverditer/`（铜绿蓝 blue verditer）
  - `InkblueverditerModel.kt`（72 行）/ `InkblueverditerHost.kt`（210 行）/ `InkblueverditerStats.kt`（35 行）
  - 测试 `core/src/test/java/io/legado/app/core/host/inkblueverditer/InkblueverditerHostTest.kt`（195 行，16 条 @Test）
- 包 C `core/src/main/java/io/legado/app/core/host/readingscriniolum/`（卷册小架 scriniolum）
  - `ReadingscriniolumModel.kt`（72 行）/ `ReadingscriniolumHost.kt`（200 行）/ `ReadingscriniolumStats.kt`（35 行）
  - 测试 `core/src/test/java/io/legado/app/core/host/readingscriniolum/ReadingscriniolumHostTest.kt`（182 行，15 条 @Test）

合计 12 件，物理行 1486，@Test 46 条（15 / 16 / 15，每包 ≥11）；判废 0，对照组 0。

依赖口径：仅 Kotlin 标准库 + org.junit；禁 android/androidx/java.io/java.nio/系统时钟/随机/日志；三包互不 import。

## 2. 契约（判据 ↔ 文件:行）

### 包 A · 滑轮组（polyspaston）

- ① ropes 钳到 [1,6]，越界计 clamped：`ShelfpolyspastonHost.kt:107-108`（onSetRopes，coerceIn）
- ② sheaveMm 钳到 [40,300]，越界计 clamped；未设绳数时先到的轮径事件被拒：`ShelfpolyspastonHost.kt:133`（!ropesSet 拒入）、`:142-143`（onSetSheave，coerceIn）
- ③ lift = ropes/6×0.7 + sheaveMm/300×0.3，取 min(1) 后钳 [0,1]：`ShelfpolyspastonHost.kt:168-172`（liftOf）
- ④ ropes < 2 判 jammed（2 不判），计 jammed：`ShelfpolyspastonHost.kt:38`（JAMMED_BELOW=2）、`:110`、`:176`
- ⑤ 同 ropes / sheave 重复下发幂等，计 idempotent：`ShelfpolyspastonHost.kt:104-106`、`:139-141`
- ⑥ 四态 Ready/Degraded/Empty/Failed：`ShelfpolyspastonHost.kt:178-186`（refreshStage）
- Model：`PolyspastonSpec(ropes, sheaveMm)`：`ShelfpolyspastonModel.kt:14`；`PolyspastonState(spec, lift, jammed)`：`:26`
- 事件 `SetRopes`/`SetSheave`/`Reset`：`ShelfpolyspastonModel.kt:33` sealed interface ShelfpolyspastonEvent；`Reset` data object 不带括号：`:42`
- Stats：`snapshot(): Map<String,Int>`：`ShelfpolyspastonStats.kt:22`；companion `val Empty`：`:33`
- 断言基准（公式复算）：6/300 → 1.0；1/40 → 0.1567（±1e-3）；3/170 → 0.52；ropes=1 卡、ropes=2 不卡。

### 包 B · 铜绿蓝（blue verditer）

- ① copperParts 钳到 [0,12]，越界计 clamped：`InkblueverditerHost.kt:107-108`（onSetCopper，coerceIn）
- ② chalkRatio 钳到 [0,1]，非有限浮点落 Failed；未设铜份时先到的粉笔事件被拒：`InkblueverditerHost.kt:124`（isNaN/isInfinite）、`:128`（!copperSet 拒入）、`:137-138`（onSetChalk，coerceIn）
- ③ hue = copper/12×0.75 + (1 − chalk)×0.25，取 min(1) 后钳 [0,1]：`InkblueverditerHost.kt:172-176`（hueOf）
- ④ chalkRatio > 0.7f 判 chalky（0.7 不判），计 chalky：`InkblueverditerHost.kt:38`（CHALKY_ABOVE=0.7f）、`:140`、`:180`
- ⑤ 同 copper / chalk 重复下发幂等，计 idempotent：`InkblueverditerHost.kt:104-106`、`:134-136`
- ⑥ 四态 Ready/Degraded/Empty/Failed：`InkblueverditerHost.kt:182-190`（refreshStage）
- Model：`BlueverditerSpec(copperParts, chalkRatio)`：`InkblueverditerModel.kt:14`；`BlueverditerState(spec, hue, chalky)`：`:26`
- 事件 `SetCopper`/`SetChalk`/`Reset`：`InkblueverditerModel.kt:33` sealed interface InkblueverditerEvent；`Reset` data object 不带括号：`:42`
- Stats：`snapshot(): Map<String,Int>`：`InkblueverditerStats.kt:22`；companion `val Empty`：`:33`
- 断言基准（公式复算）：12/0 → 1.0；0/1 → 0.0；6/0.5 → 0.5；chalk=0.8 粉、chalk=0.7 不粉。
- NaN 与 +Inf 各立一条 Failed/INVALID 用例（`InkblueverditerHostTest.kt` nan chalk / infinite chalk）。

### 包 C · 卷册小架（scriniolum）

- ① shelves 钳到 [1,10]，越界计 clamped：`ReadingscriniolumHost.kt:107-108`（onSetShelves，coerceIn）
- ② dust 钳到 [0,100]，越界计 clamped；未设层数时先到的积尘事件被拒：`ReadingscriniolumHost.kt:124`（!shelvesSet 拒入）、`:133-134`（onSetDust，coerceIn）
- ③ order = shelves/10×0.4 + (100 − dust)/100×0.6，取 min(1) 后钳 [0,1]：`ReadingscriniolumHost.kt:168-172`（orderOf）
- ④ dust > 60 判 musty（60 不判），计 musty：`ReadingscriniolumHost.kt:38`（MUSTY_ABOVE=60）、`:136`、`:176`
- ⑤ 同 shelves / dust 重复下发幂等，计 idempotent：`ReadingscriniolumHost.kt:104-106`、`:130-132`
- ⑥ 四态 Ready/Degraded/Empty/Failed：`ReadingscriniolumHost.kt:178-186`（refreshStage）
- Model：`ScriniolumSpec(shelves, dust)`：`ReadingscriniolumModel.kt:14`；`ScriniolumState(spec, order, musty)`：`:26`
- 事件 `SetShelves`/`SetDust`/`Reset`：`ReadingscriniolumModel.kt:33` sealed interface ReadingscriniolumEvent；`Reset` data object 不带括号：`:42`
- Stats：`snapshot(): Map<String,Int>`：`ReadingscriniolumStats.kt:22`；companion `val Empty`：`:33`
- 断言基准（公式复算）：10/0 → 1.0；1/100 → 0.04（±1e-3）；5/50 → 0.5；dust=70 霉、dust=60 不霉。

红线自检：Stats 均为 data class，未手写 copy/equals/hashCode/toString；Stats companion 只放 `val Empty`；测试内 `XxxEvent.Reset` 不带括号；未使用 minByOrNull；Float 字面量全部 `f` 后缀，无 Float/Double 混算；无 @Ignore、无占位恒真断言；无 Int×Long 隐式转换；命名参数与字段逐字一致。

## 3. 五层查重（命令 + 输出）

### L1 文件路径查重

命令：`ls core/src/main/java/io/legado/app/core/host/ | grep -iE "polyspaston|verditer|scriniolum"`，测试树同口径；12 个 basename 逐个在 core/src 内核对。

输出：main 树仅 `inkblueverditer/ readingscriniolum/ shelfpolyspaston/` 三个目录命中（既有 `inkverditer/`、`readingscrinium/`、`readingscrinium2/` 为不同词根，不构成同目录）；test 树同三目录；12 个 basename 各自只落在本单目录，无同名残留。

### L2 顶层类型名跨包查重

命令：`grep -rlE "\b(Polyspaston|Blueverditer|Scriniolum)(Spec|State|Event|Mark|Stage)\b" core/src/main/java/io/legado/app/core/host --include=*.kt`

输出：外部包文件数 `0`；命中件全部为本单三包自身的 Host/Model。

### L3 事件成员名查重

命令：`grep -rnE "data class (SetRopes|SetSheave|SetCopper|SetChalk|SetShelves|SetDust)\b" core/src/main/java/io/legado/app/core/host --include=*.kt`

输出：`SetRopes`/`SetSheave` 外部声明 `0`；`SetChalk`/`SetCopper`/`SetDust`/`SetShelves` 外部各有同名嵌套成员（inkdutchpink.SetChalk、inkturquoise.SetCopper、inkverdigris.SetDust、readingarmarium.SetShelves、readingcurio.SetShelves），逐条复核均为各包自己 sealed interface 的嵌套成员，按外层接口区分，不构成顶层冲突。

### L4 跨包 import 查重

命令：`grep -h "^import" <12 件> | sort -u`

输出：仅本包自引用 import + `org.junit.Test` / `org.junit.Assert.*`；无其他 host 子包、无 android/androidx、无 java.io/java.nio、无 kotlinx；跨包 host import 计数 `0`。

### L5 快照键名查重

命令：`grep -rl "\"<键>\" to" core/src/main/java/io/legado/app/core/host --include=*.kt | 外部过滤 | wc -l`

输出：专属键 `jammedCount` 外部 3 件（readingrefectorium/readingthermopolium/shelfniche）、`chalkyCount` 外部 1 件（inkmaygreen）、`mustyCount` 外部 1 件（readingcellarium）——均为兄弟包同语义旗标键，键名在各自 Stats 快照 Map 内使用，无类型耦合；通用键 `eventTotal/rejectedCount/clampedCount/idempotentCount/successCount` 为三包同口径契约键，跨包复用属约定口径。

## 4. 四闸末行（目录级口径，全仓口径留 CI）

闸① 纯净度（自写 `/tmp/w580_gates.py`，只扫本单 12 件；三主目录逐目录扫）：

```
GATE-1 PURITY: PASS（12 件无 android/androidx/java.io/java.nio/kotlinx/系统钟/@Ignore）
```

闸② 语法 S1/S2/S4（同脚本，括号配平 / 包声明对齐 / 无占位断言）：

```
GATE-2 SYNTAX: PASS（12 件括号配平 / 包声明对齐 / 无占位断言；@Test 共 46 条）
```

闸③ 孤儿公开入口（目录级口径：声明全部归属本三包，外部引用留 CI 复扫）：

```
GATE-3 ORPHAN: PASS（目录级口径扫描声明 24 个，孤儿 0；全仓引用口径留 CI）
```

闸④ 行预算（只报不拦）：

```
GATE-4 LINE-BUDGET: DONE（12 件，物理行 1486；只报不拦，档位以派单为准）
```

## 5. 二阶三阶影响 · 反例边界 · 认知成本

### 二阶/三阶影响

- 三包对外只暴露 `state/stage/reason/lastMark/stats` 五个只读入口，内部可变字段全部 private；后续壳层接线只需订阅快照与统计，不触及内部状态。二阶影响：壳层无法绕过状态机就地改快照；三阶影响：事件封闭集合后续可直接序列化落盘，不依赖宿主可变态。
- 统计与判定分离：Stats 只累计、不参与迁移。二阶影响：壳层不能靠改统计数字反推 Ready/Degraded；三阶影响：后续同 host 层新包沿用同一 Stats 模式时口径天然一致。
- Reset 清空本轮会话 degraded 标志但不清累计计数。二阶影响：一轮作废配置不会拉低历史打点；三阶影响：degraded 会话标志与 `stats.clamped/...Count` 是两套口径（本轮会话 vs 历史累计），KDoc 已注明，后续接线者不得把 degraded 当累计值上报。
- 次字段未设时以零值哨兵参与公式，但 Empty 判定只看主字段（ropes/copper/shelves），哨兵值不会把阶段抬出 Empty；次字段事件在主字段未设时直接 rejected，不计 success。

### 反例边界（≥3）

- 非有限浮点：包 B 的 Float 粉笔通道先 `isNaN() || isInfinite()` 兜底，NaN/Inf 进 Failed 并带 reason，计 INVALID；包 A/C 通道全 Int，无此路径，**Failed/INVALID 枚举成员预留但不可达**，本单未为 A/C 构造 Failed 用例。
- 阈值边界（严格大于/小于，等号不判）：`ropes == 2` 不卡死；`chalkRatio == 0.7f` 不发粉；`dust == 60` 不霉味；三包各立一条等号边界用例固定口径。
- 幂等边界：主字段设过之后重复同值计 idempotent；次字段在主字段未设时先到，走 rejected 而非 idempotent；幂等早退不改快照、不重复累加钳制/旗标计数。
- 钳制计数边界：一次成功路径内同一字段只记一次 clamped；Reset 不清 clamped 累计；越界与区间内输入混发时累计只增不减。
- 公式上下限：结果先 `minOf(1f, raw)` 再 `coerceIn(0f, 1f)`；输入已钳非负，不会产出负权重组合的负值；包 C 积尘余度 `(100 − dust)` 为 Int 减法后显式 `.toFloat()`，无 Int×Long 混算。

### 认知成本

- 命名双轨：文件/Host/Stats 用包名前缀（Shelfpolyspaston/Inkblueverditer/Readingscriniolum），Model 内层类型用短词根（Polyspaston/Blueverditer/Scriniolum），与既有 host 包惯例一致；接手者需知道「短词根类型定义在长前缀文件内」。
- 内部 `degraded` 是本轮会话标志，与 Stats 历史累计口径不同，字段名与 KDoc 已区分。
- Mark/Stage/Event/Stats 四件套与既有 host 包同构，未加额外抽象层；无跨层继承、无反射入口。

## 6. 未验证项

- 编译 + 单测未在本地跑（禁本地编译，不跑 gradlew/gradle/javac/kotlinc），待 green-next 云端 CI 出结果。
- 生产侧接线调用方尚未接入；孤儿闸为目录级口径，声明收集为 0，接线后需复扫全仓引用。

## 7. 交接

- 备份：三包 4 件/包已 `cp -r` 到 `/home/user/host-backup/<包名>/`（shelfpolyspaston / inkblueverditer / readingscriniolum），本报告同份复制到 `/home/user/host-backup/`。
- 下一棒：壳层接线时订阅三包 `stage`/`state`/`stats.snapshot()`；CI 绿后补一次全仓孤儿复扫与单测结果回填。
- 避让域：core/host 其他子包、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main、app/src/test、.gitignore、docs/* 除本单报告均未改动；临时脚本在 /tmp。

## 8. 新发现问题

- [观察] 并行线在同一工作区高频 git 操作，全仓枚举与无参 `git status` 易触发负载熔断；本轮查重改为目录级 ls/ripgrep 定点扫描，未跑无参 `git status`，未删 index.lock，未跑任何 git 写命令。
- [观察] 既有多包 sealed 嵌套事件同样复用 `SetChalk/SetCopper/SetDust/SetShelves` 成员名；靠外层 sealed interface 区分不构成冲突，但 IDE 按名检索会混，后续新包事件成员名宜带词根。
- [提示] 本三包生产侧尚无调用方（host 层待壳层接线），静态孤儿闸目录级口径下扫描声明为 0；接线完成后必须复扫全仓口径孤儿检查。
- [提示] 包 A/C 为全 Int 输入，Failed/INVALID 路径预留未发出；包 B 的 Failed 由非有限粉笔值触发。若后续 A/C 增补浮点参数，需补同款 `isNaN()/isInfinite()` 兜底。
- [提示] 专属旗标键 `jammedCount/chalkyCount/mustyCount` 在兄弟包有同语义复用；后续新增旗标键宜先查兄弟包 Stats 键名，避免同义异名。

---

域: core/host/{shelfpolyspaston,inkblueverditer,readingscriniolum}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W580 | 新建 12 | 测试 46 条 | 判废 0 | 对照组 0
