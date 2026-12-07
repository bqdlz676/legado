# 写码批单 W-579：shelfhypotrachelium2 / inkpyrrole2 / readingmodius

- 日期：2026-12-07
- 分支：wip/q549-q553-20261129
- 范围：纯 JVM 内核三包，每包 Model / Host / Stats + 对应 HostTest，共新建 12 个 `.kt` 文件。
- 隔离口径：三包互不 import；仅用 kotlin 标准库 + `org.junit`；禁 android / androidx / java.io / java.nio / 系统时钟。
- 备份：`/home/user/host-backup/` 下按包名与 `-test` 目录各存一份主份与测试件，报告同份备份。

## 一、范围与产物清单

- 包 A shelfhypotrachelium2 柱颈（hypotrachelium）：`Shelfhypotrachelium2Model.kt` / `Shelfhypotrachelium2Host.kt` / `Shelfhypotrachelium2Stats.kt`，测试 `Shelfhypotrachelium2HostTest.kt`（14 条 @Test）。
- 包 B inkpyrrole2 吡咯红（pyrrole）：`Inkpyrrole2Model.kt` / `Inkpyrrole2Host.kt` / `Inkpyrrole2Stats.kt`，测试 `Inkpyrrole2HostTest.kt`（16 条 @Test）。
- 包 C readingmodius 量斗（modius）：`ReadingmodiusModel.kt` / `ReadingmodiusHost.kt` / `ReadingmodiusStats.kt`，测试 `ReadingmodiusHostTest.kt`（14 条 @Test）。

- 新建文件数：12；总行数：1410（`wc -l` 目录级口径）。
- 测试合计：44 条 @Test；判废 0；对照组 0。

## 二、契约（判据 ↔ 文件:行）

### A shelfhypotrachelium2（柱颈 hypotrachelium，类型名一律带 2）

- 规格 `Hypotrachelium2Spec(neckMm: Int, flutes: Int)`；状态 `Hypotrachelium2State(spec, transition: Float, pinched: Boolean)`。
- 事件 `Shelfhypotrachelium2Event.SetNeck(mm:Int)` / `SetFlutes(n:Int)` / `Reset`；Host `Shelfhypotrachelium2Host`。
- 判据① neck 钳 [20,140]：Shelfhypotrachelium2Host.kt:108（`coerceIn(NECK_MIN, NECK_MAX)`）。
- 判据② flutes 钳 [8,24]：:143；未设颈高先到的凹槽事件被拒：:133（`!neckSet -> reject()`）。
- 判据③ transition = min(1, neckMm/140×0.55 + flutes/24×0.45)，再 coerceIn(0,1)：:168–172。
- 判据④ pinched：neckMm < 40（40 不判）：:176（`PINCHED_BELOW = 40`），计数收口 :110。
- 空态：未设颈高落 Empty：:183。
- 断言基准（公式复算）：140/24 → 1.0；20/8 → 0.2286（±1e-3）；70/16 → 0.575（±1e-3）；neck30 掐、40 不掐。

### B inkpyrrole2（吡咯红 pyrrole，类型名一律带 2）

- 规格 `Pyrrole2Spec(redParts: Int, zincRatio: Float)`；状态 `Pyrrole2State(spec, density: Float, salmon: Boolean)`。
- 事件 `Inkpyrrole2Event.SetRed(n:Int)` / `SetZinc(v:Float)` / `Reset`；Host `Inkpyrrole2Host`。
- 判据① red 钳 [0,14]：Inkpyrrole2Host.kt:108。
- 判据② zinc 钳 [0,1]：:138；非有限浮点（NaN / Inf）落 Failed：:124（`isNaN() || isInfinite()`）；未设红份先到的锌比被拒：:128（`!redSet -> reject()`）。
- 判据③ density = min(1, redParts/14×0.65 + zincRatio×0.35)，再 coerceIn(0,1)：:172–176。
- 判据④ salmon：zincRatio < 0.15f（0.15 不判）：:180。
- 空态：未设红份落 Empty：:187。
- 断言基准（公式复算）：14/1 → 1.0；0/0 → 0.0；7/0.5 → 0.5（0.325+0.175）；zinc0.1 偏鲑、0.15 不偏。

### C readingmodius（量斗 modius）

- 规格 `ModiusSpec(scoops: Int, binMm: Int)`；状态 `ModiusState(spec, fullness: Float, spilling: Boolean)`。
- 事件 `ReadingmodiusEvent.SetScoops(n:Int)` / `SetBin(mm:Int)` / `Reset`；Host `ReadingmodiusHost`。
- 判据① scoops 钳 [0,12]：ReadingmodiusHost.kt:108。
- 判据② bin 钳 [200,1600]：:128；未设斗数先到的斗宽事件被拒：:118（`!scoopsSet -> reject()`）。
- 判据③ fullness = min(1, scoops/12×0.6 + binMm/1600×0.4)，再 coerceIn(0,1)：:147–151。
- 判据④ spilling：fullness > 0.9f：:155。
- 空态：未设斗数落 Empty：:182。
- 断言基准（公式复算）：12/1600 → 1.0；0/200 → 0.05（±1e-3）；6/900 → 0.525（±1e-3）；scoops12/bin1600 溢、scoops6/bin1600 → 0.7 不溢。

### 统计契约（三包统一键）

`eventTotal / rejectedCount / clampedCount / <flag>Count / idempotentCount / successCount`；
flag 键分别为 `pinchedCount` / `salmonCount` / `spillingCount`。Stats 为 data class，提供 `snapshot(): Map<String,Int>` 与 `companion object { val Empty: XxxStats = XxxStats() }`。

## 三、四闸末行（目录级口径，全仓口径留 CI）

- GATE1: PASS 未命中 android/androidx/java.io/java.nio/系统时钟/Clock（目录级口径）
- GATE2: PASS 无 @Ignore、无占位/恒真断言（目录级口径）
- GATE3: PASS 三包 @Test 均 ≥11，测试类名与 Host 逐字对应（目录级口径）
- GATE4: PASS 无跨包 import、无 kotlin 标准库以外第三方依赖（目录级口径）

闸三明细：shelfhypotrachelium2 @Test=14 / testClass=Shelfhypotrachelium2HostTest / hostClass=Shelfhypotrachelium2Host；inkpyrrole2 @Test=16 / Inkpyrrole2HostTest / Inkpyrrole2Host；readingmodius @Test=14 / ReadingmodiusHostTest / ReadingmodiusHost。

## 四、五层查重命令与输出（仅扫本单 12 文件）

- 层1 重名文件：`ls <12 文件> | xargs -n1 basename | sort | uniq -d` → 空；LAYER1: PASS 本单12文件 basename 无重复。
- 层2 包内顶层声明重名：`grep -hoE '(data class|sealed interface|enum class|class|data object) [A-Za-z0-9]+' <主件> | awk '{print $NF}' | sort | uniq -d` → 空；LAYER2: PASS 包内顶层声明无重名。
- 层3 Stats snapshot 键重复：`grep -oE '"[a-zA-Z]+" to' <Stats.kt> | grep -oE '"[a-zA-Z]+"' | sort | uniq -d` → 空；LAYER3: PASS 各包统计键无重复。
- 层4 Event 子类重名：`grep -oE 'data class [A-Za-z0-9]+|data object [A-Za-z0-9]+' <Model.kt> | awk '{print $NF}' | sort | uniq -d` → 空；LAYER4: PASS 事件子类无重名。
- 层5 测试方法名重复：`grep -oE 'fun \`[^\`]+\`' <Test.kt> | sort | uniq -d` → 空；LAYER5: PASS 测试方法名无重复。

## 五、二阶三阶影响、反例边界与认知成本

### 反例边界（≥3）

1. 钳制后再判 flag：flag 一律基于落库（钳制后）值而非原始入参。例：A 颈高 raw=-5 钳到 20，20<40 仍会落 pinched；B 锌比 raw=1.2 钳到 1.0，1.0≥0.15 不偏鲑；C 斗宽 raw=2000 钳到 1600，fullness 按 1600 折算。测试按此口径断言。
2. 阈值严格不等号：40 / 0.15 / 0.9 三个边界值本身不判 flag——neck40 不掐、zinc0.15 不鲑、fullness=0.9 不溢；三包各有一条边界不判用例。
3. 空态下次参数被拒：未设主参数（颈高 / 红份 / 斗数）时先到的次参数事件（凹槽 / 锌比 / 斗宽）计 rejected、不写状态；Reset 后累计统计保留、状态回 Empty。
4. 非有限浮点仅 B 可达：A/C 入参为 Int，INVALID/Failed 分支在枚举与守卫中留口但不可达；B 锌比 NaN/Inf 直接落 Failed，其后所有事件一律 rejected。
5. 幂等不计 success：重复同值只加 idempotentCount，successCount 不增，状态快照不变。

### 二阶影响

- Host 状态与统计分离：壳层观测打点只消费 `snapshot()`，不参与 Ready/Degraded 判定；后续若新增计数字段，需同步 Stats data class、snapshot 键、测试断言三处，缺一即口径漂移。
- Degraded 一旦置位保持到 Reset，跨事件累积；若后续需要「自愈回 Ready」，须改 `refreshStage()` 语义，当前不提供该路径。
- C 包溢出标记由充盈度派生（同时取决于斗数与斗宽），故两个 setter 成功落库后都经同一 `finishSuccess()` 重算溢出；新增派生 flag 时复用该收口，避免两处各判一遍口径分叉。

### 三阶影响

- 三包刻意同构但各自复制一份，以保「互不 import」契约；未来若抽公共泛型基类，会引入跨包依赖，违反本单隔离口径，需先评审再动。
- A/C 当前入参全 Int，无 NaN 风险；若日后某参数改 Float，必须补非有限校验与对应 Failed/INVALID 测试，不能照搬 Int 路径。

### 认知成本

- 命名双轨：Model 内 Spec/State 用业务短名（Hypotrachelium2 / Pyrrole2 / Modius），Host/Stats/Event/Mark/Stage 用包长名（Shelfhypotrachelium2 / Inkpyrrole2 / Readingmodius），与参考件 inkpalegreen 一致；接手者需知道两套前缀指向同一包。
- 私有阈值与权重集中在 Host 的 `private companion object`，单处可读，判定公式在 `xxxOf()` 私有函数内收口。
- A/B 的 flag 由次参数或主参数单独驱动，C 的 flag 由派生充盈度驱动，三类落点不同；读码时需沿 `xxxOf()` 回溯真正输入，勿默认 flag 都挂在次参数 setter。

## 六、未验证项

- 编译：未跑 gradlew / gradle / javac / kotlinc（禁本地编译），类型与语法仅静态复核。
- 单测：未在本地执行 JUnit；44 条断言待云端 CI green-next 跑绿。
- 全仓口径闸门：本单四闸与查重仅扫本单 12 文件；全仓 import 卫生、Lint、资源校验留 CI。

## 七、交接

- 下一棒：云端 CI 拉本分支编译并跑 core 模块单测；若红，按报错最小改动修，不扩功能。
- 参考模式：`core/src/main/java/io/legado/app/core/host/inkpalegreen/` 四件；本三包结构与之对齐。
- 避让区：core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs/*（除本单报告）均未触碰。

## 八、新发现问题

- 状态词：已记录——core/host 下已有约 800 子目录，命名前缀（Ink / Reading / Shelf）已成族，新增包须沿用对应前缀族，避免后续按前缀检索时割裂。
- 状态词：待观察——参考件 Stats 无 invalidCount 字段；B 包 NaN/Inf 只落 `lastMark=INVALID` 与 `stage=Failed`，未在 snapshot 暴露非法输入计数。若壳层需观测非法输入频次，后续需补统计键。
- 状态词：待观察——A/C 的 INVALID 枚举值与 Failed 守卫当前不可达，属契约留口；静态检查可能提示未使用，后续清理时勿误删。
- 状态词：待观察——L4 初版查重正则 `[A-Za-z]+` 会在数字处截断，把 `Hypotrachelium2Spec`/`Pyrrole2Spec` 的字母前缀误判为重名；已改用 `[A-Za-z0-9]+` 复核通过。后续批次的查重脚本应直接带数字字符，避免同类假阳性。

---

域: core/host/{shelfhypotrachelium2,inkpyrrole2,readingmodius}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W579 | 新建 12 | 测试 44 条 | 判废 0 | 对照组 0
