# 写码批单 W-577：shelfcatena / inkprussian / readingambulatio

- 日期：2026-12-07
- 分支：wip/q549-q553-20261129
- 范围：纯 JVM 内核三包，每包 Model / Host / Stats + 对应 HostTest，共新建 12 个 `.kt` 文件。
- 隔离口径：三包互不 import；仅用 kotlin 标准库 + `org.junit`；禁 android / androidx / java.io / java.nio / 系统时钟。
- 备份：`/home/user/host-backup/` 下按包名与 `-test` 目录各存一份主份与测试件，报告同份备份。

## 一、范围与产物清单

| 包 | 主件路径（core/src/main/java/io/legado/app/core/host/<包>/） | 测试件（core/src/test/java/io/legado/app/core/host/<包>/） |
| --- | --- | --- |
| shelfcatena 链索 | ShelfcatenaModel.kt / ShelfcatenaHost.kt / ShelfcatenaStats.kt | ShelfcatenaHostTest.kt（14 条 @Test） |
| inkprussian 普鲁士蓝 | InkprussianModel.kt / InkprussianHost.kt / InkprussianStats.kt | InkprussianHostTest.kt（17 条 @Test） |
| readingambulatio 园径 | ReadingambulatioModel.kt / ReadingambulatioHost.kt / ReadingambulatioStats.kt | ReadingambulatioHostTest.kt（14 条 @Test） |

- 新建文件数：12；总行数：1423（`wc -l` 目录级口径）。
- 测试合计：45 条 @Test；判废 0；对照组 0。

## 二、契约（判据 ↔ 文件:行）

### A shelfcatena（链索 catena）

- 规格 `CatenaSpec(links: Int, linkMm: Int)`；状态 `CatenaState(spec, continuity: Float, brittle: Boolean)`。
- 事件 `CatenaEvent.SetLinks(n:Int)` / `SetLink(mm:Int)` / `Reset`；Host `ShelfcatenaHost`。
- 判据① links 钳 [2,20]：ShelfcatenaHost.kt:108（`coerceIn(LINKS_MIN, LINKS_MAX)`）。
- 判据② linkMm 钳 [10,90]：ShelfcatenaHost.kt:134；未设链节先到的节长事件被拒：:124（`!linksSet -> reject()`）。
- 判据③ continuity = min(1, links/20×0.55 + linkMm/90×0.45)，再 coerceIn(0,1)：:168–172。
- 判据④ brittle：linkMm < 25（25 不判）：:136、:176（`BRITTLE_BELOW = 25`，:38）。
- 空态：未设链节落 Empty：:183。
- 断言基准（公式复算）：20/90 → 1.0；2/10 → 0.105（±1e-3）；10/50 → 0.525（±1e-3）；link20 脆、25 不脆。

### B inkprussian（普鲁士蓝）

- 规格 `PrussianSpec(ironParts: Int, acidRatio: Float)`；状态 `PrussianState(spec, depth: Float, bronzing: Boolean)`。
- 事件 `InkprussianEvent.SetIron(n:Int)` / `SetAcid(v:Float)` / `Reset`；Host `InkprussianHost`。
- 判据① iron 钳 [0,16]：InkprussianHost.kt:108。
- 判据② acid 钳 [0,1]：:138；非有限浮点（NaN/Inf）落 Failed：:124（`isNaN() || isInfinite()`）；未设铁份先到的酸比被拒：:128（`!ironSet -> reject()`）。
- 判据③ depth = min(1, iron/16×0.75 + acid×0.25)，再 coerceIn(0,1)：:172–176。
- 判据④ bronzing：acid > 0.6f（0.6 不判）：:140、:180（`BRONZING_ABOVE = 0.6f`，:38）。
- 空态：未设铁份落 Empty：:187。
- 断言基准（公式复算）：16/1 → 1.0；0/0 → 0.0；8/0.5 → 0.5（0.375+0.125）；acid0.7 泛铜、0.6 不泛。

### C readingambulatio（园径 ambulatio）

- 规格 `AmbulatioSpec(gardenMm: Int, hedges: Int)`；状态 `AmbulatioState(spec, calm: Float, open: Boolean)`。
- 事件 `ReadingambulatioEvent.SetGarden(mm:Int)` / `SetHedges(n:Int)` / `Reset`；Host `ReadingambulatioHost`。
- 判据① gardenMm 钳 [1500,7000]：ReadingambulatioHost.kt:111。
- 判据② hedges 钳 [0,10]：:146；未设园径先到的绿篱事件被拒：:136（`!gardenSet -> reject()`）。
- 判据③ calm = min(1, hedges/10×0.6 + (7000−gardenMm)/5500×0.4)，再 coerceIn(0,1)：:171–175。
- 判据④ open：gardenMm > 5500（5500 不判）：:113、:179（`OPEN_ABOVE = 5500`，:38）。
- 空态：未设园径落 Empty：:186。
- 断言基准（公式复算）：1500/10 → 1.0；7000/0 → 0.0；4250/5 → 0.5（0.3+0.2）；garden6000 空旷、5500 不空旷。

### 统计契约（三包统一键）

`eventTotal / rejectedCount / clampedCount / <flag>Count / idempotentCount / successCount`；
flag 键分别为 `brittleCount` / `bronzingCount` / `openCount`。Stats 为 data class，提供 `snapshot(): Map<String,Int>` 与 `companion object { val Empty: XxxStats = XxxStats() }`。

## 三、四层闸门末行（目录级口径，全仓口径留 CI）

- GATE1: PASS 未命中 android/androidx/java.io/java.nio/系统时钟/Clock（目录级口径）
- GATE2: PASS 无 @Ignore、无占位/恒真断言（目录级口径）
- GATE3: PASS 三包 @Test 均 ≥11，测试类名与 Host 逐字对应（目录级口径）
- GATE4: PASS 无跨包 import、无 kotlin 标准库以外第三方依赖（目录级口径）

闸三明细：shelfcatena @Test=14 / testClass=ShelfcatenaHostTest / hostFile=ShelfcatenaHost；inkprussian @Test=17 / InkprussianHostTest / InkprussianHost；readingambulatio @Test=14 / ReadingambulatioHostTest / ReadingambulatioHost。

## 四、五层查重命令与输出（仅扫本单 12 文件）

- 层1 重名文件：`ls <12 文件> | xargs -n1 basename | sort | uniq -d` → 空；LAYER1: PASS 本单12文件 basename 无重复。
- 层2 包内顶层声明重名：`grep -hoE '(data class|sealed interface|enum class|class|data object) [A-Za-z0-9]+' <主件> | awk '{print $NF}' | sort | uniq -d` → 空；LAYER2: PASS 包内顶层声明无重名。
- 层3 Stats snapshot 键重复：`grep -oE '"[a-zA-Z]+" to' <Stats.kt> | grep -oE '"[a-zA-Z]+"' | sort | uniq -d` → 空；LAYER3: PASS 各包统计键无重复。
- 层4 Event 子类重名：`grep -oE 'data class [A-Za-z]+|data object [A-Za-z]+' <Model.kt> | awk '{print $NF}' | sort | uniq -d` → 空；LAYER4: PASS 事件子类无重名。
- 层5 测试方法名重复：`grep -oE 'fun \`[^\`]+\`' <Test.kt> | sort | uniq -d` → 空；LAYER5: PASS 测试方法名无重复。

## 五、二阶三阶影响、反例边界与认知成本

### 反例边界（≥3）

1. 钳制后再判 flag：flag 一律基于落库（钳制后）值而非原始入参。例：A 节长 raw=5 钳到 10，10<25 仍判 brittle；B 酸比 raw=1.2 钳到 1.0，1.0>0.6 仍判 bronzing；C 园径 raw=8000 钳到 7000，7000>5500 仍判 open。测试按此口径断言。
2. 阈值严格不等号：25 / 0.6 / 5500 三个边界值本身不判 flag，三包各有一条边界不判用例（link25、acid0.6、garden5500）。
3. 空态下次参数被拒：未设主参数时先到的次参数事件计 rejected、不写状态；Reset 后累计统计保留、状态回 Empty。
4. 非有限浮点仅 B 可达：A/C 入参为 Int，INVALID/Failed 分支在枚举与守卫中留口但不可达；B 酸比 NaN/Inf 直接落 Failed，其后所有事件一律 rejected。
5. 幂等不计 success：重复同值只加 idempotentCount，successCount 不增，状态快照不变。

### 二阶影响

- Host 状态与统计分离：壳层观测打点只消费 `snapshot()`，不参与 Ready/Degraded 判定；后续若新增计数字段，需同步 Stats data class、snapshot 键、测试断言三处，缺一即口径漂移。
- Degraded 一旦置位保持到 Reset，跨事件累积；若后续需要「自愈回 Ready」，须改 `refreshStage()` 语义，当前不提供该路径。

### 三阶影响

- 三包刻意同构但各自复制一份，以保「互不 import」契约；未来若抽公共泛型基类，会引入跨包依赖，违反本单隔离口径，需先评审再动。
- A/C 当前入参全 Int，无 NaN 风险；若日后某参数改 Float，必须补非有限校验与对应 Failed/INVALID 测试，不能照搬 Int 路径。

### 认知成本

- 命名双轨：Model 内 Spec/State 用业务短名（Catena / Prussian / Ambulatio），Host/Stats/Event/Mark/Stage 用包长名（Shelfcatena / Inkprussian / Readingambulatio），与参考件 inkpalegreen 一致；接手者需知道两套前缀指向同一包。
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

---

域: core/host/{shelfcatena,inkprussian,readingambulatio}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W577 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0
