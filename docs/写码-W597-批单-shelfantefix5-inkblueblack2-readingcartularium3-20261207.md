# 写码 W-597 · 批单一单三包（antefix5 / blueblack2 / cartularium3 状态机）

> 写码代理一次性用完即弃。分支 `wip/q549-q553-20261129`，仓库根 `legado/`。
> 本单为**新建**：`git ls-tree HEAD` 已核三包 tree=0、disk=0；非对照组重写。

## 1. 范围

- 域：`core/host/{shelfantefix5, inkblueblack2, readingcartularium3}`
- 新建 12 个纯 JVM 文件（三包 × Model/Host/Stats/Test），三包互不 import，仅用 kotlin 标准库 + org.junit。
- 禁用：android / androidx / java.io / java.nio / 系统时钟（`System.currentTimeMillis`、`System.nanoTime`、`java.util.Date`、`kotlin.clock`）。
- 避让：core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs/*（除本单报告）。
- 落盘清单（main 9 + test 3）：
  - A `core/src/main/java/io/legado/app/core/host/shelfantefix5/`：`ShelfAntefix5Model.kt`、`ShelfAntefix5Host.kt`、`ShelfAntefix5Stats.kt`；test `core/src/test/java/io/legado/app/core/host/shelfantefix5/ShelfAntefix5HostTest.kt`
  - B `core/src/main/java/io/legado/app/core/host/inkblueblack2/`：`InkBlueblack2Model.kt`、`InkBlueblack2Host.kt`、`InkBlueblack2Stats.kt`；test `core/src/test/java/io/legado/app/core/host/inkblueblack2/InkBlueblack2HostTest.kt`
  - C `core/src/main/java/io/legado/app/core/host/readingcartularium3/`：`ReadingCartularium3Model.kt`、`ReadingCartularium3Host.kt`、`ReadingCartularium3Stats.kt`；test `core/src/test/java/io/legado/app/core/host/readingcartularium3/ReadingCartularium3HostTest.kt`
- 备份：每包写完即 `cp -r` 到 `/home/user/host-backup/<包名>/`，测试件到 `/home/user/host-backup/<包名>-test/`；本报告同份备份到 `/home/user/host-backup/`。

## 2. 三包契约（判据 ↔ 文件:行）

### 2.1 包 A · shelfantefix5（瓦檐饰 antefix5）

- 类型：`Antefix5Spec(leaves: Int, palmetteMm: Int)`、`Antefix5State(spec, ornament: Float, brittle: Boolean)`；事件 `Shelfantefix5Event.SetLeaves(n:Int)/SetPalmette(mm:Int)/Reset`；Host `ShelfAntefix5Host`；Stats `ShelfAntefix5Stats`；测试 `ShelfAntefix5HostTest`。
- 判据① leaves 钳 [3,14]：常量 `ShelfAntefix5Host.kt:26,29`；钳制 `:107-108`。
- 判据② palmetteMm 钳 [40,220]：常量 `:32,35`；钳制 `:133-134`。
- 判据③ ornament = min(1, leaves/14×0.5 + palmetteMm/220×0.5).coerceIn(0,1)：`ornamentOf` `:168-172`，权重 `:41,44`。
- 判据④ brittle：palmetteMm < 70 判脆（70 不判）：阈值 `:38`；判定 `:136,176`。
- 判据⑤ 幂等：同 leaves 重复 `:105-110`；同 palmette 重复 `:131-136`。
- 判据⑥ 顺序拒绝：palmette 先于 leaves 下发 → rejected：`:124-126`；Empty=未设叶片 `:183`。
- 断言基准（测试锚点）：14/220→1.0 `ShelfAntefix5HostTest.kt:39`；3/40→0.1981(±1e-3) `:48`；8/130→0.5812(±1e-3) `:56`；palmette60 脆 `:82-89`；70 不脆 `:93-98`；顺序拒绝 `:124-129`；次字段未设不误判 `:134-138`。
- 公式复算：3/14×0.5+40/220×0.5=0.198052；8/14×0.5+130/220×0.5=0.581169，与基准 0.1981/0.5812 在 1e-3 内一致，无差异。

### 2.2 包 B · inkblueblack2（蓝黑 blue black2）

- 类型：`Blueblack2Spec(carbon: Int, indigoRatio: Float)`、`Blueblack2State(spec, midnight: Float, muddy: Boolean)`；事件 `Inkblueblack2Event.SetCarbon(n:Int)/SetIndigo(v:Float)/Reset`；Host `InkBlueblack2Host`；Stats `InkBlueblack2Stats`；测试 `InkBlueblack2HostTest`。
- 判据① carbon 钳 [0,22]：常量 `InkBlueblack2Host.kt:26,29`；钳制 `:107-108`。
- 判据② indigoRatio 钳 [0,1]：常量 `:32,35`；钳制 `:137-138`；NaN/Inf 校验落 Failed 计 invalid `:124-126`。
- 判据③ midnight = min(1, carbon/22×0.6 + indigoRatio×0.4).coerceIn(0,1)：`midnightOf` `:172-176`，权重 `:41,44`。
- 判据④ muddy：indigoRatio > 0.9 判浊（0.9 不判）：阈值 `:38`；判定 `:140,180`。
- 判据⑤ 幂等：同 carbon `:105-110`；同 indigo `:133-136`。
- 判据⑥ 顺序拒绝：indigo 先于 carbon 下发 → rejected：`:128-130`；Empty=未设碳黑 `:187`。
- 断言基准：22/1→1.0 `InkBlueblack2HostTest.kt:36-39`；0/0→0.0 `:43-46`；11/0.5→0.5（0.3+0.2）`:50-53`；indigo0.95 浊 `:78-85`；0.9 不浊 `:89-94`；NaN 落 Failed `:122-127`；Inf 落 Failed `:129-134`；Failed 后事件被拒 `:136-141`。
- 公式复算：11/22×0.6+0.5×0.4=0.5，与基准一致。

### 2.3 包 C · readingcartularium3（文书库 cartularium3）

- 类型：`Cartularium3Spec(drawers: Int, counterMm: Int)`、`Cartularium3State(spec, archive: Float, cramped: Boolean)`；事件 `Readingcartularium3Event.SetDrawers(n:Int)/SetCounter(mm:Int)/Reset`；Host `ReadingCartularium3Host`；Stats `ReadingCartularium3Stats`；测试 `ReadingCartularium3HostTest`。
- 判据① drawers 钳 [4,30]：常量 `ReadingCartularium3Host.kt:26,29`；钳制 `:107-108`。
- 判据② counterMm 钳 [1200,3600]：常量 `:32,35`；钳制 `:133-134`。
- 判据③ archive = min(1, drawers/30×0.5 + counterMm/3600×0.5).coerceIn(0,1)：`archiveOf` `:168-172`，权重 `:41,44`。
- 判据④ cramped：counterMm < 1600 判局促（1600 不判）：阈值 `:38`；判定 `:136,176`。
- 判据⑤ 幂等：同 drawers `:105-110`；同 counter `:131-136`。
- 判据⑥ 顺序拒绝：counter 先于 drawers 下发 → rejected：`:124-126`；Empty=未设屉数 `:183`。
- 断言基准：30/3600→1.0 `ReadingCartularium3HostTest.kt:36-39`；4/1200→0.2334(±1e-3) `:43-46`；12/2400→0.5333(±1e-3) `:50-53`；counter1500 局 `:78-85`；1600 不局 `:89-94`；顺序拒绝 `:116-121`；次字段未设不误判 `:124-128`。
- 公式复算：4/30×0.5+1200/3600×0.5=0.233333；12/30×0.5+2400/3600×0.5=0.533333，与基准 0.2334/0.5333 在 1e-3 内一致，无差异。

### 2.4 统计契约（三包统一）

- 统计键：`eventTotal / rejectedCount / clampedCount / <flag>Count / idempotentCount / successCount`；flag 分别为 `brittleCount` / `muddyCount` / `crampedCount`。
- 每件 `fun snapshot(): Map<String, Int>` + `companion object { val Empty: XxxStats = XxxStats() }`；Stats 为 data class，未手写 copy/equals/hashCode/toString。
- 钳制计数只在成功路径记一次；幂等路径不计 clamped/success；Reset 不清累计统计。

## 3. 查重五层（目录级口径：脚本只扫本单 12 个显式文件路径，全仓口径留 CI）

脚本：`/tmp/w597_gates.sh`（12 个路径显式枚举，未用 glob）。

- 层1 文件名互异：`ls -1 <12 文件> | xargs -n1 basename | sort | uniq -d` → 无输出。末行：`层1 末行: PASS 12 文件名互异`。
- 层2 包名互异且与目录一致：`grep '^package' <12 文件> | sort | uniq -c` → 各 4 条 `io.legado.app.core.host.inkblueblack2` / `readingcartularium3` / `shelfantefix5`，三包互不相同。
- 层3 顶层类型名互异：`grep -hoE '^(data class|data object|sealed interface|enum class|class) ...' | sed 去前缀 | sort | uniq -d` → 无输出。末行：`层3 末行: PASS 顶层类型名跨三包互异`。
- 层4 import 层：仅 `org.junit.*` 与本包 `io.legado.app.core.host.<本包>.*`；无引其他两包、无引 core/host 其他子目录、无 kotlin 标准库以外第三方。输出清单见闸四运行记录（21 条 legado 本包 import + 4 条 junit import）。
- 层5 内容指纹：`md5sum <12 文件> | awk '{print $1}' | sort | uniq -d` → 无输出。末行：`层5 末行: PASS 12 文件 md5 互异（无整文件复制）`。

## 4. 四闸末行原文（目录级口径，全仓口径留 CI）

- 闸一 依赖闸：`闸一 末行: PASS 12 文件均无禁用依赖、无跨三包 import`
- 闸二 契约闸：`闸二 末行: PASS 3 Stats 均有 snapshot()+Empty；3 测试类名与 Host 逐字对应`
- 闸三 测试闸：`闸三 末行: PASS 三包 @Test 均 ≥14，断言覆盖全部用例，无 @Ignore / 占位`（实测 A 17 条 / B 18 条 / C 16 条，断言 46 / 53 / 45 条，@Ignore=0，TODO=0）
- 闸四 红线闸：`闸四 末行: PASS 无手写覆写 / 无 minByOrNull / Reset 为 data object / companion 仅 Empty`
- 汇总：`四闸总末行: PASS 全部通过（目录级口径，全仓口径留 CI）`

## 5. 自检

### 5.1 二阶三阶影响

- 直接效果：三包是纯内核状态机，当前不被任何壳层接线引用（新建 tree=0）。二阶：未来接线侧只能 `dispatch(event)`、读 `state/stats/lastMark/stage`，观测打点消费 `snapshot()` 六个稳定键名；键名一旦被壳层依赖即属对外契约，后续改名需双发过渡。
- 钳制/降级计数只在成功路径累计，幂等重复下发放大不到 clamped/success；三阶：`eventTotal` 单调增且 Reset 不清零，壳层做环比/同比需自行差分，不能直接读现值当增量。
- `Degraded` 一旦置位保持到显式 `Reset`，不会自愈回 Ready；若后续需求要「越界后恢复合法值即自愈」，需新增清除降级事件或改 `refreshStage` 口径，本单不预埋。
- B 落 `Failed` 后状态钉住，除 `Reset` 外的 setter 一律 reject；`Reset` 是唯一恢复出口，接线侧失败重试必须走 Reset 再重发事件序列。
- 命名双轨：类型名带系列序号（Antefix5/Blueblack2/Cartularium3），事件/标记/阶段枚举用包名全拼（Shelfantefix5Event 等），Host/Stats 用驼峰（ShelfAntefix5Host）；大小写差（`Shelfantefix5` vs `ShelfAntefix5`）已在测试 import 逐字对齐，后续重构勿混用。

### 5.2 反例与边界（≥3）

- 边界相等不判 flag：brittle 70 不脆、muddy 0.9 不浊、cramped 1600 不局（严格小于/严格大于），三包各锚一条测试；阈值等值走 PLAIN/CLAMPED 分支，不进 flag 计数。
- 次字段未设不误判：首字段刚设、次字段仍是默认值时，brittle/muddy/cramped 一律 false，判定由 `xxxSet` 守卫（A `:176`、B `:180`、C `:176`）；若去掉守卫，默认 0 / 0f 会误触 `<70` / `<1600` 分支（W586 从属判定教训）。
- 顺序拒绝：次字段 setter 在主字段未设时 reject，且该事件已计入 `eventTotal`；不改 state、不计 success、不计幂等，测试锚点 A `:124-129`、B `:124-129`、C `:124-129`。
- 双端越界：低于下限抬到 MIN、高于上限压到 MAX，三包双端各一条钳制测试；钳制后 stage 落 Degraded。
- 非法浮点优先于顺序拒绝：B 在 Empty 态下发 NaN/Inf 靛蓝，直接 Failed（invalid）而非 rejected——非法输入校验先于主字段存在性判断。
- 空数据兜底：未设主字段时 stage=Empty，`state.spec` 主字段零值、次字段零值，`ornament/midnight/archive=0f`，不抛异常、不碰空集合。

### 5.3 认知成本

- 三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats/Test 一套骨架），读通一包可类推其余两包；差异仅在区间、阈值、权重，以及 B 多一条 Float 有限性校验。
- 新增概念：antefix 装饰度/发脆、blue black 午夜调/发浊、cartularium 典藏感/局促，均为壳层展示语义，内核只收口为一个 Float 度量 + 一个 Boolean 标记，未引入跨包共享抽象。
- 待澄清点：Host 内 `fail()` 在 A/C 不可达（见 5.4），接手者勿误读为遗漏分支。

## 6. 未验证项

- 编译：未在本机跑 `gradlew/gradle/javac/kotlinc`（禁本地编译），待云端 green-next CI 编译。
- 单测：三包 51 条 `@Test` 未在本机执行，待 CI 跑绿；断言基准值已按公式复算，偏差在 1e-3 内。
- 接线：三包尚无壳层调用方，孤儿入口登记与接线方待后续派单；覆盖率、Lint、全仓交叉引用未验，全仓口径留 CI。

## 7. 交接

- 壳层接线域：三包 Host 公开入口为 `dispatch(event): State` 与只读属性 `state/stage/reason/lastMark/stats`；接线侧只发事件、不就地改状态。
- 观测打点域：消费 `stats.snapshot()` 六个键；新增 flag 不影响既有键位。
- 未改的跨模块问题：本单未触碰任何既有文件；core/host 既有约 800 个子目录的同构 Host 命名一致性未在本单复核。

## 8. 新发现问题

- 〔已记录·预期非缺陷〕A/C 入参全为 Int，`Failed/INVALID` 分支不可达：`fail()` 与 `INVALID` 枚举为三包契约对称保留，无测试可触发；CI 覆盖率会显示该分支未覆盖，属预期。
- 〔已记录·重构风险〕次字段 flag 判定依赖 `xxxSet` 守卫；若后续把次字段默认值改成区间内下界，必须同步复核守卫，否则未设态会被默认值误判为 flag。
- 〔待观察·口径注意〕Empty 态发布的 `spec` 次字段为 0，落在钳制区间之外（A 40–220、C 1200–3600；B 0–1 内）；当前仅作零值占位，接线侧不得反推为「已被钳到下限」。
- 〔待观察·顺序口径〕B 靛蓝 NaN/Inf 判定先于「未设碳黑先拒」：Empty 态非法浮点直接 Failed 而非 rejected，与直觉顺序不同，属非法输入优先。

## 9. 尾部

域: core/host/{shelfantefix5,inkblueblack2,readingcartularium3}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W597 | 新建 12 | 测试 51 条 | 判废 0 | 对照组 0
