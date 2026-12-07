# 写码批单 W-583 · readingcubicularium / shelfanthemion3 / inkterreverte2

- 分支：wip/q549-q553-20261129
- 日期：2026-12-07
- 性质：新建单（三包 12 件纯 JVM，未跟踪，写完即备份）
- 域：core/host/{readingcubicularium,shelfanthemion3,inkterreverte2}

## 1. 范围

新建 12 个纯 JVM 文件（三包 × Model/Host/Stats/Test）：

- 包 A `core/src/main/java/io/legado/app/core/host/readingcubicularium/`（居室读格 cubicularium）
  - `ReadingcubiculariumModel.kt`（72 行）/ `ReadingcubiculariumHost.kt`（215 行）/ `ReadingcubiculariumStats.kt`（35 行）
  - 测试 `core/src/test/java/io/legado/app/core/host/readingcubicularium/ReadingcubiculariumHostTest.kt`（154 行，14 条 @Test）
- 包 B `core/src/main/java/io/legado/app/core/host/shelfanthemion3/`（花叶饰 anthemion，3 避让已占的 shelfanthemion / shelfanthemion2）
  - `Shelfanthemion3Model.kt`（72 行）/ `Shelfanthemion3Host.kt`（215 行）/ `Shelfanthemion3Stats.kt`（35 行）
  - 测试 `core/src/test/java/io/legado/app/core/host/shelfanthemion3/Shelfanthemion3HostTest.kt`（154 行，14 条 @Test）
- 包 C `core/src/main/java/io/legado/app/core/host/inkterreverte2/`（土绿 terre verte，2 避让已占的 inkterreverte）
  - `Inkterreverte2Model.kt`（72 行）/ `Inkterreverte2Host.kt`（220 行）/ `Inkterreverte2Stats.kt`（35 行）
  - 测试 `core/src/test/java/io/legado/app/core/host/inkterreverte2/Inkterreverte2HostTest.kt`（175 行，16 条 @Test）

合计 12 件，物理行 1454，@Test 44 条（14 / 14 / 16，每包 ≥11）；判废 0，对照组 0。

依赖口径：仅 Kotlin 标准库 + org.junit；禁 android/androidx/java.io/java.nio/系统时钟/随机/日志；三包互不 import。

## 2. 契约（判据 ↔ 文件:行）

### 包 A · 居室读格（cubicularium）

- ① cells 钳到 [1, 12]，越界计 clamped：`ReadingcubiculariumHost.kt:111`（onSetCells，coerceIn）
- ② deskMm 钳到 [500, 1800]，越界计 clamped；未设格数时先到的案宽事件被拒：`ReadingcubiculariumHost.kt:128`（!cellsSet 拒入）、`:138`（onSetDesk，coerceIn）
- ③ seclusion = (12−格数)/11×0.55 + 案宽/1800×0.45，取 min(1) 后钳 [0,1]：`ReadingcubiculariumHost.kt:172-177`（seclusionOf）
- ④ deskMm > 1500 判 stifling（1500 不判），计 stifling：`ReadingcubiculariumHost.kt:38`（STIFLING_ABOVE=1500）、`:140`、`:181`
- ⑤ 同 cells / desk 重复下发幂等，计 idempotent：`ReadingcubiculariumHost.kt:105-107`、`:132-134`
- ⑥ 四态 Ready/Degraded/Empty/Failed：`ReadingcubiculariumHost.kt:183-191`（refreshStage）
- Model：`CubiculariumSpec(cells, deskMm)`：`ReadingcubiculariumModel.kt:14`；`CubiculariumState(spec, seclusion, stifling)`：`:26`
- 事件 `SetCells`/`SetDesk`/`Reset`：`ReadingcubiculariumModel.kt:33` sealed interface ReadingcubiculariumEvent；`Reset` data object 不带括号：`:42`
- Stats：`snapshot(): Map<String,Int>`：`ReadingcubiculariumStats.kt:22`；companion `val Empty`：`:33`
- 断言基准（公式复算）：1/1800 → 1.0；12/500 → 0.125；6/1150 → 0.5875（±1e-3；派单附注 0.5861 为手算截断笔误，见第 8 节）；desk=1600 闷、desk=1500 不闷。

### 包 B · 花叶饰（anthemion）

- ① petals 钳到 [2, 16]，越界计 clamped：`Shelfanthemion3Host.kt:111`（onSetPetals，coerceIn）
- ② curlMm 钳到 [5, 80]，越界计 clamped；未设瓣数时先到的卷度事件被拒：`Shelfanthemion3Host.kt:128`（!petalsSet 拒入）、`:138`（onSetCurl，coerceIn）
- ③ flourish = 瓣数/16×0.6 + 卷度/80×0.4，取 min(1) 后钳 [0,1]：`Shelfanthemion3Host.kt:172-177`（flourishOf）
- ④ curlMm < 15 判 stiff（15 不判），计 stiff：`Shelfanthemion3Host.kt:38`（STIFF_BELOW=15）、`:140`、`:181`
- ⑤ 同 petals / curl 重复下发幂等，计 idempotent：`Shelfanthemion3Host.kt:105-107`、`:132-134`
- ⑥ 四态 Ready/Degraded/Empty/Failed：`Shelfanthemion3Host.kt:183-191`（refreshStage）
- Model：`Anthemion3Spec(petals, curlMm)`：`Shelfanthemion3Model.kt:14`；`Anthemion3State(spec, flourish, stiff)`：`:26`
- 事件 `SetPetals`/`SetCurl`/`Reset`：`Shelfanthemion3Model.kt:33` sealed interface Shelfanthemion3Event；`Reset` data object 不带括号：`:42`
- Stats：`snapshot(): Map<String,Int>`：`Shelfanthemion3Stats.kt:22`；companion `val Empty`：`:33`
- 断言基准（公式复算）：16/80 → 1.0；2/5 → 0.1；8/40 → 0.5；curl=10 僵、curl=15 不僵。

### 包 C · 土绿（terre verte）

- ① earthParts 钳到 [0, 16]，越界计 clamped：`Inkterreverte2Host.kt:111`（onSetEarth，coerceIn）
- ② ironRatio 钳到 [0, 1]，非有限浮点落 Failed；未设土份时先到的铁比事件被拒：`Inkterreverte2Host.kt:128`（!earthSet 拒入）、`:132`（isNaN/isInfinite）、`:143`（onSetIron，coerceIn）
- ③ olive = 土份/16×0.7 + 铁比×0.3，取 min(1) 后钳 [0,1]：`Inkterreverte2Host.kt:177-182`（oliveOf）
- ④ ironRatio > 0.65f 判 muddy（0.65 不判），计 muddy：`Inkterreverte2Host.kt:38`（MUDDY_ABOVE=0.65f）、`:145`、`:186`
- ⑤ 同 earth / iron 重复下发幂等，计 idempotent：`Inkterreverte2Host.kt:105-107`、`:137-139`
- ⑥ 四态 Ready/Degraded/Empty/Failed：`Inkterreverte2Host.kt:188-196`（refreshStage）
- Model：`Terreverte2Spec(earthParts, ironRatio)`：`Inkterreverte2Model.kt:14`；`Terreverte2State(spec, olive, muddy)`：`:26`
- 事件 `SetEarth`/`SetIron`/`Reset`：`Inkterreverte2Model.kt:33` sealed interface Inkterreverte2Event；`Reset` data object 不带括号：`:42`
- Stats：`snapshot(): Map<String,Int>`：`Inkterreverte2Stats.kt:22`；companion `val Empty`：`:33`
- 断言基准（公式复算）：16/1 → 1.0；0/0 → 0.0；8/0.5 → 0.5；iron=0.7 浑、iron=0.65 不浑。
- NaN 与 +Inf 各立一条 Failed/INVALID 用例（`Inkterreverte2HostTest.kt` nan iron / infinite iron）。

红线自检：Stats 均为 data class，未手写 copy/equals/hashCode/toString；Stats companion 只放 `val Empty`；测试内 `XxxEvent.Reset` 不带括号；未使用 minByOrNull；Float 字面量全部 `f` 后缀，无 Float/Double 混算；无 @Ignore、无占位恒真断言；无 Int×Long 隐式转换；命名参数与字段逐字一致。

## 3. 五层查重（命令 + 输出）

### L1 文件路径查重

命令：`ls core/src/main/java/io/legado/app/core/host/ | grep -iE "cubicularium|anthemion3|inkterreverte2"`，测试树同口径。

输出：main 树仅 `inkterreverte2/ readingcubicularium/ shelfanthemion3/` 三个目录命中；test 树同三目录；既有 `readingcubiculum/ readingcubiculum2/ shelfanthemion/ shelfanthemion2/ inkterreverte/` 为不同词根 / 不同后缀，不构成同目录；12 个 basename 各自只落在本单目录，无同名残留。

### L2 顶层类型名跨包查重

命令：`grep -rlE "\b(CubiculariumSpec|CubiculariumState|ReadingcubiculariumEvent|ReadingcubiculariumMark|ReadingcubiculariumStage|Anthemion3Spec|Anthemion3State|Shelfanthemion3Event|Shelfanthemion3Mark|Shelfanthemion3Stage|Terreverte2Spec|Terreverte2State|Inkterreverte2Event|Inkterreverte2Mark|Inkterreverte2Stage)\b" core/src/main/java/io/legado/app/core/host --include=*.kt`

输出：外部包文件数 `0`；命中件全部为本单三包自身的 Host/Model。

### L3 事件成员名查重

命令：`grep -rnE "data class (SetCells|SetDesk|SetPetals|SetCurl|SetEarth|SetIron)\b" core/src/main/java/io/legado/app/core/host --include=*.kt`

输出：`SetCells/SetDesk/SetPetals/SetCurl/SetEarth/SetIron` 在兄弟包各有同名嵌套成员（如 readingcancellus/readingcoffer/readinglocutory.SetCells、inktable/readingcoffer/readingcarrel.SetDesk、inkblossom/shelfanthemia/shelfanthemion2/shelfechinus/shelfrosette.SetPetals、shelfacanthus.SetCurl、inkvandyke2.SetEarth、inkburntumber/inkgallnut/inklogwood/inknutgall/inkochre/inkprussian/inkredochre/inkumber.SetIron），逐条复核均为各包自己 sealed interface 的嵌套成员，按外层接口区分，不构成顶层冲突。

### L4 跨包 import 查重

命令：python 显式枚举 12 件，逐行解析 `import`（脚本在 /tmp/w583_gates.py 同口径）。

输出：仅本包自引用 import + `org.junit.Test` / `org.junit.Assert.*`；跨包 host import 计数 `0`；android/androidx/java.io/java.nio/kotlinx import 计数 `0`。

### L5 快照键名查重

命令：`grep -rl "\"<键>\" to" core/src/main/java/io/legado/app/core/host --include=*.kt`，外部过滤本单三目录。

输出：专属键 `stiflingCount` 外部 0 件；`stiffCount` 外部 3 件（bookclasp/inkorchid/shelfacanthus）；`muddyCount` 外部 2 件（inkcadmiumorange/inkvandyke2）——均为兄弟包同语义旗标键，键名在各自 Stats 快照 Map 内使用，无类型耦合；通用键 `eventTotal/rejectedCount/clampedCount/idempotentCount/successCount` 为三包同口径契约键，跨包复用属约定口径。

## 4. 四闸末行（目录级口径，全仓口径留 CI）

闸① 纯净度（自写 `/tmp/w583_gates.py`，只扫本单 12 件；三主目录逐目录扫）：

```
GATE-1 PURITY: PASS（12 件无 android/androidx/java.io/java.nio/kotlinx/系统钟/@Ignore/Random/println；违禁 0）
```

闸② 语法 S1/S2/S4（同脚本，括号配平 / 包声明对齐 / 无占位断言）：

```
GATE-2 SYNTAX: PASS（12 件括号配平 / 包声明对齐 / 无占位断言；@Test 共 44 条；异常 0）
```

闸③ 孤儿公开入口（目录级口径：声明全部归属本三包，外部引用留 CI 复扫）：

```
GATE-3 ORPHAN: PASS（目录级口径扫描声明 33 个，孤儿 0；全仓引用口径留 CI）
```

闸④ 行预算（只报不拦）：

```
GATE-4 LINE-BUDGET: DONE（12 件，物理行 1454；只报不拦，档位以派单为准）
```

## 5. 二阶三阶影响 · 反例边界 · 认知成本

### 二阶/三阶影响

- 三包对外只暴露 `state/stage/reason/lastMark/stats` 五个只读入口，内部可变字段全部 private；后续壳层接线只需订阅快照与统计，不触及内部状态。二阶影响：壳层无法绕过状态机就地改快照；三阶影响：事件封闭集合后续可直接序列化落盘，不依赖宿主可变态。
- 统计与判定分离：Stats 只累计、不参与迁移。二阶影响：壳层不能靠改统计数字反推 Ready/Degraded；三阶影响：后续同 host 层新包沿用同一 Stats 模式时口径天然一致。
- Reset 清空本轮会话 degraded 标志但不清累计计数。二阶影响：一轮作废配置不会拉低历史打点；三阶影响：degraded 会话标志与 `stats.clamped/...Count` 是两套口径（本轮会话 vs 历史累计），KDoc 已注明，后续接线者不得把 degraded 当累计值上报。
- 次字段未设时以零值哨兵参与公式，但 Empty 判定只看主字段（cells/petals/earth），哨兵值不会把阶段抬出 Empty；次字段事件在主字段未设时直接 rejected，不计 success。

### 反例边界（≥3）

- 非有限浮点：包 C 的 Float 铁比通道先 `isNaN() || isInfinite()` 兜底，NaN/Inf 进 Failed 并带 reason，计 INVALID，不增 success/rejected；包 A/B 通道全 Int，无此路径，**Failed/INVALID 枚举成员预留但不可达**，本单未为 A/B 构造 Failed 用例。
- 阈值边界（严格大于/小于，等号不判）：`deskMm == 1500` 不闷塞；`curlMm == 15` 不僵直；`ironRatio == 0.65f` 不发浑；三包各立一条等号边界用例固定口径。
- 幂等边界：主字段设过之后重复同值计 idempotent；次字段在主字段未设时先到，走 rejected 而非 idempotent；幂等早退不改快照、不重复累加钳制/旗标计数。
- 钳制计数边界：一次成功路径内同一字段只记一次 clamped；Reset 不清 clamped 累计；越界与区间内输入混发时累计只增不减。
- 公式上下限：结果先 `minOf(1f, raw)` 再 `coerceIn(0f, 1f)`；输入已钳非负，不会产出负权重组合的负值；Int 除法处先显式 `.toFloat()`，无 Int×Long 混算。

### 认知成本

- 命名双轨：文件/Host/Stats 用包名前缀（Readingcubicularium/Shelfanthemion3/Inkterreverte2），Model 内层类型用短词根（Cubicularium/Anthemion3/Terreverte2），与既有 host 包惯例一致；接手者需知道「短词根类型定义在长前缀文件内」。
- 内部 `degraded` 是本轮会话标志，与 Stats 历史累计口径不同，字段名与 KDoc 已区分。
- Mark/Stage/Event/Stats 四件套与既有 host 包同构，未加额外抽象层；无跨层继承、无反射入口。

## 6. 未验证项

- 编译 + 单测未在本地跑（禁本地编译，不跑 gradlew/gradle/javac/kotlinc），待 green-next 云端 CI 出结果。
- 生产侧接线调用方尚未接入；孤儿闸为目录级口径，声明收集为 0，接线后需复扫全仓引用。

## 7. 交接

- 备份：三包 4 件/包已 `cp -r` 到 `/home/user/host-backup/<包名>/`（readingcubicularium / shelfanthemion3 / inkterreverte2），本报告同份复制到 `/home/user/host-backup/`。
- 下一棒：壳层接线时订阅三包 `stage`/`state`/`stats.snapshot()`；CI 绿后补一次全仓孤儿复扫与单测结果回填。
- 避让域：core/host 其他子包、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main、app/src/test、.gitignore、docs/* 除本单报告均未改动；临时脚本在 /tmp。

## 8. 新发现问题

- [观察] 派单附注包 A 6/1150 基准 0.5861（0.2986+0.2875）与公式复算 0.5875 差 0.0014；复算 6/11×0.55=0.3000、1150/1800×0.45=0.2875，合计 0.5875，0.2986 系手算先把 6/11 截断为 0.543 再乘 0.55 丢精度。落码与断言按公式口径取 0.5875±1e-3；若按 0.5861 断言，公式产出的 0.5875 落在 ±1e-3 区间外，CI 会误红。
- [观察] 并行线在同一工作区高频 git 操作，全仓枚举与无参 `git status` 易触发负载熔断；本轮查重改为目录级 ls/ripgrep 定点扫描，未跑无参 `git status`，未删 index.lock，未跑任何 git 写命令。
- [提示] 既有多包 sealed 嵌套事件同样复用 `SetCells/SetDesk/SetPetals/SetCurl/SetEarth/SetIron` 成员名；靠外层 sealed interface 区分不构成冲突，但 IDE 按名检索会混，后续新包事件成员名宜带词根。
- [提示] 本三包生产侧尚无调用方（host 层待壳层接线），静态孤儿闸目录级口径下扫描声明为 0；接线完成后必须复扫全仓口径孤儿检查。
- [提示] 包 A/B 为全 Int 输入，Failed/INVALID 路径预留未发出；包 C 的 Failed 由非有限铁比值触发。若后续 A/B 增补浮点参数，需补同款 `isNaN()/isInfinite()` 兜底。
- [提示] 专属旗标键 `stiffCount/muddyCount` 在兄弟包有同语义复用，`stiflingCount` 暂无复用；后续新增旗标键宜先查兄弟包 Stats 键名，避免同义异名。

---

域: core/host/{readingcubicularium,shelfanthemion3,inkterreverte2}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W583 | 新建 12 | 测试 44 条 | 判废 0 | 对照组 0
