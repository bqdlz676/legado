# 写码批单 W-578：shelfsigillum / inkboneglue / readingcharta

- 日期：2026-12-07
- 分支：wip/q549-q553-20261129
- 范围：纯 JVM 内核三包，每包 Model / Host / Stats + 对应 HostTest，共新建 12 个 `.kt` 文件。
- 隔离口径：三包互不 import；仅用 kotlin 标准库 + `org.junit`；禁 android / androidx / java.io / java.nio / 系统时钟。
- 备份：`/home/user/host-backup/` 下按包名与 `-test` 目录各存一份主份与测试件，报告同份备份。

## 一、范围与产物清单

- 包 A shelfsigillum 印章（sigillum）
  - 主件（core/src/main/java/io/legado/app/core/host/shelfsigillum/）：ShelfsigillumModel.kt（72 行）/ ShelfsigillumHost.kt（200 行）/ ShelfsigillumStats.kt（35 行）
  - 测试件（core/src/test/java/io/legado/app/core/host/shelfsigillum/）：ShelfsigillumHostTest.kt（152 行，14 条 @Test）
- 包 B inkboneglue 骨胶（bone glue）
  - 主件（core/src/main/java/io/legado/app/core/host/inkboneglue/）：InkboneglueModel.kt（72 行）/ InkboneglueHost.kt（210 行）/ InkboneglueStats.kt（35 行）
  - 测试件（core/src/test/java/io/legado/app/core/host/inkboneglue/）：InkboneglueHostTest.kt（182 行，17 条 @Test）
- 包 C readingcharta 纸卷（charta）
  - 主件（core/src/main/java/io/legado/app/core/host/readingcharta/）：ReadingchartaModel.kt（72 行）/ ReadingchartaHost.kt（200 行）/ ReadingchartaStats.kt（35 行）
  - 测试件（core/src/test/java/io/legado/app/core/host/readingcharta/）：ReadingchartaHostTest.kt（154 行，14 条 @Test）
- 新建文件数：12；总行数：1419（`wc -l` 目录级口径）。
- 测试合计：45 条 @Test；判废 0；对照组 0。

## 二、契约（判据 ↔ 文件:行）

### A shelfsigillum（印章 sigillum）

- 规格 `SigillumSpec(stampMm: Int, presses: Int)`；状态 `SigillumState(spec, imprint: Float, blurry: Boolean)`。
- 事件 `SigillumEvent.SetStamp(mm:Int)` / `SetPresses(n:Int)` / `Reset`；Host `ShelfsigillumHost`。
- 判据① stampMm 钳 [10,60]：ShelfsigillumHost.kt:108（`coerceIn(STAMP_MIN, STAMP_MAX)`，阈值 :26/:29）。
- 判据② presses 钳 [1,5]：:143（阈值 :32/:35）；未设印面先到的压印事件被拒：:133（`!stampSet -> reject()`）。
- 判据③ imprint = min(1, stampMm/60×0.5 + presses/5×0.5)，再 coerceIn(0,1)：:168–172。
- 判据④ blurry：stampMm > 45（45 不判）：:110、:176（`BLURRY_ABOVE = 45`，:38）。
- 空态：未设印面落 Empty：:183。
- 断言基准（公式复算）：60/5 → 1.0；10/1 → 0.1833（±1e-3）；30/3 → 0.55；stamp50 糊、45 不糊。

### B inkboneglue（骨胶 bone glue）

- 规格 `BoneglueSpec(glueParts: Int, waterRatio: Float)`；状态 `BoneglueState(spec, tack: Float, gelled: Boolean)`。
- 事件 `InkboneglueEvent.SetGlue(n:Int)` / `SetWater(v:Float)` / `Reset`；Host `InkboneglueHost`。
- 判据① glueParts 钳 [0,20]：InkboneglueHost.kt:108（阈值 :26/:29）。
- 判据② waterRatio 钳 [0,1]：:138（阈值 :32/:35）；非有限浮点（NaN/Inf）落 Failed：:124（`isNaN() || isInfinite()`）；未设胶份先到的水比被拒：:128（`!glueSet -> reject()`）。
- 判据③ tack = min(1, glueParts/20×0.7 + (1 − 水比)×0.3)，再 coerceIn(0,1)：:172–176。
- 判据④ gelled：waterRatio > 0.8f（0.8 不判）：:140、:180（`GELLED_ABOVE = 0.8f`，:38）。
- 空态：未设胶份落 Empty：:187。
- 断言基准（公式复算）：20/0 → 1.0；0/1 → 0.0；10/0.5 → 0.5（0.35+0.15）；water0.9 凝、0.8 不凝。

### C readingcharta（纸卷 charta）

- 规格 `ChartaSpec(sheets: Int, rackMm: Int)`；状态 `ChartaState(spec, tidy: Float, tangled: Boolean)`。
- 事件 `ReadingchartaEvent.SetSheets(n:Int)` / `SetRack(mm:Int)` / `Reset`；Host `ReadingchartaHost`。
- 判据① sheets 钳 [1,40]：ReadingchartaHost.kt:108（阈值 :26/:29）。
- 判据② rackMm 钳 [300,1200]：:134（阈值 :32/:35）；未设纸张数先到的架宽事件被拒：:124（`!sheetsSet -> reject()`）。
- 判据③ tidy = min(1, rackMm/1200×0.6 + (40 − sheets)/39×0.4)，再 coerceIn(0,1)：:168–172。
- 判据④ tangled：rackMm < 450（450 不判）：:136、:176（`TANGLED_BELOW = 450`，:38）。
- 空态：未设纸张数落 Empty：:183。
- 断言基准（公式复算）：1200/1 → 1.0（0.6+0.4）；300/40 → 0.15（±1e-3）；750/20 → 0.5801（±1e-3）；rack400 缠、450 不缠。

### 统计契约（三包统一键）

`eventTotal / rejectedCount / clampedCount / <flag>Count / idempotentCount / successCount`；
flag 键分别为 `blurryCount` / `gelledCount` / `tangledCount`。Stats 为 data class，提供 `snapshot(): Map<String,Int>` 与 `companion object { val Empty: XxxStats = XxxStats() }`；未手写 copy/equals/hashCode/toString。

## 三、四闸末行（目录级口径，全仓口径留 CI）

- GATE1: PASS 括号配平/条件尾逗号（目录级口径，12 文件）
- GATE2: PASS 未命中 android/androidx/java.io/java.nio/系统时钟/@Ignore/占位断言（目录级口径）
- GATE3: PASS 三包 @Test 均 ≥11，测试类名与 Host 逐字对应（目录级口径）；明细：shelfsigillum @Test=14 / inkboneglue @Test=17 / readingcharta @Test=14
- GATE4: PASS 无跨包 import、无 kotlin 标准库以外第三方依赖（目录级口径）

## 四、五层查重命令与输出（仅扫本单 12 文件）

- 层1 重名文件：`ls <12 文件> | xargs -n1 basename | sort | uniq -d` → 空；LAYER1: PASS 本单12文件 basename 无重复。
- 层2 包内顶层声明重名：`grep -hoE '(data class|sealed interface|enum class|class|data object) [A-Za-z0-9_]+' <主件> | awk '{print $NF}' | sort | uniq -d` → 空；LAYER2: PASS 包内顶层声明无重名。
- 层3 Stats snapshot 键重复：`grep -oE '"[a-zA-Z]+" to' <Stats.kt> | grep -oE '"[a-zA-Z]+"' | sort | uniq -d` → 空；LAYER3: PASS 各包统计键无重复。
- 层4 Event 子类重名：`grep -oE 'data class [A-Za-z]+|data object [A-Za-z]+' <Model.kt> | awk '{print $NF}' | sort | uniq -d` → 空；LAYER4: PASS 事件子类无重名。
- 层5 测试方法名重复：`grep -oE 'fun \`[^\`]+\`' <Test.kt> | sort | uniq -d` → 空；LAYER5: PASS 测试方法名无重复。

## 五、二阶三阶影响、反例边界与认知成本

### 反例边界（≥3）

1. 钳制后再判 flag：flag 一律基于落库（钳制后）值而非原始入参。例：A 印面 raw=4 钳到 10，10 不糊；B 水比 raw=1.3 钳到 1.0，1.0>0.8 仍判 gelled；C 架宽 raw=200 钳到 300，300<450 仍判 tangled。测试按此口径断言。
2. 阈值严格不等号：45 / 0.8 / 450 三个边界值本身不判 flag，三包各有一条边界不判用例（stamp45、water0.8、rack450）。
3. 空态下次参数被拒：未设主参数时先到的次参数事件计 rejected、不写状态；Reset 后累计统计保留、状态回 Empty。
4. 非有限浮点仅 B 可达：A/C 入参为 Int，INVALID/Failed 分支在枚举与守卫中留口但不可达；B 水比 NaN、Inf 各有一条真分支测试，落 Failed 后所有事件一律 rejected。
5. 幂等不计 success：重复同值只加 idempotentCount，successCount 不增，状态快照不变。

### 二阶影响

- Host 状态与统计分离：壳层观测打点只消费 `snapshot()`，不参与 Ready/Degraded 判定；后续若新增计数字段，需同步 Stats data class、snapshot 键、测试断言三处，缺一即口径漂移。
- Degraded 一旦置位保持到 Reset，跨事件累积；若后续需要「自愈回 Ready」，须改 `refreshStage()` 语义，当前不提供该路径。
- flag 计数归属：本批 A 的 blurry 归属主参数 stamp、C 的 tangled 归属次参数 rack（与各自判定阈值同源），计数只在归属参数的 setter 内记一次，避免双归属重复计数。

### 三阶影响

- 三包刻意同构但各自复制一份，以保「互不 import」契约；未来若抽公共泛型基类，会引入跨包依赖，违反本单隔离口径，需先评审再动。
- A/C 当前入参全 Int，无 NaN 风险；若日后某参数改 Float，必须补非有限校验与对应 Failed/INVALID 测试，不能照搬 Int 路径。

### 认知成本

- 命名双轨：Model 内 Spec/State 用业务短名（Sigillum / Boneglue / Charta），Host/Stats/Event/Mark/Stage 用包长名（Shelfsigillum / Inkboneglue / Readingcharta），与参考件 inkpalegreen 一致；接手者需知道两套前缀指向同一包。
- 私有阈值与权重集中在 Host 的 `private companion object`，单处可读，判定公式在 `xxxOf()` 私有函数内收口。

## 六、未验证项

- 编译：未跑 gradlew / gradle / javac / kotlinc（禁本地编译），类型与语法仅静态复核。
- 单测：未在本地执行 JUnit；45 条断言待云端 CI green-next 跑绿。
- 全仓口径闸门：本单四闸与查重仅扫本单 12 文件；全仓 import 卫生、Lint、资源校验留 CI。

## 七、交接

- 下一棒：云端 CI 拉本分支编译并跑 core 模块单测；若红，按报错最小改动修，不扩功能。
- 参考模式：`core/src/main/java/io/legado/app/core/host/inkpalegreen/` 四件；本三包结构与之对齐。
- 避让区：core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs/*（除本单报告）均未触碰。

## 八、新发现问题

- 状态词：已记录——core/host 下已有约 800 子目录，命名前缀（Ink / Reading / Shelf）已成族，新增包须沿用对应前缀族，避免后续按前缀检索时割裂。
- 状态词：待观察——参考件 Stats 无 invalidCount 字段；B 包 NaN/Inf 只落 `lastMark=INVALID` 与 `stage=Failed`，未在 snapshot 暴露非法输入计数。若壳层需观测非法输入频次，后续需补统计键。
- 状态词：待观察——A/C 的 INVALID 枚举值与 Failed 守卫当前不可达，属契约留口；静态检查可能提示未使用，后续清理时勿误删。
- 状态词：待观察——本批 flag 计数与参考件（flag 归次参数）归属不同，已在归属参数 setter 内计数；后续新增 flag 须先定归属，防止双计或漏计。

---

域: core/host/{shelfsigillum,inkboneglue,readingcharta}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W578 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0
