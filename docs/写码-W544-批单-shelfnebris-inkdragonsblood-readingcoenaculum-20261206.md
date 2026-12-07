# 写码 W544 · 批单 shelfnebris / inkdragonsblood / readingcoenaculum

- 单号 W544（纯 JVM）｜2026-12-06｜根 legado；仅新建 core/host 下三包各 4 件（main 9 + test 3 = 12），未碰 app/ui、既有 host 包、data_scripts、assets。
- 分支 wip/q549-q553-20261129；禁本地编译、禁 git 写操作，本单未跑 gradlew/gradle/javac/kotlinc，未提交。

## §范围
- 包 A `core/host/shelfnebris/`（鹿皮 nebris）：`ShelfnebrisModel.kt` / `ShelfnebrisHost.kt` / `ShelfnebrisStats.kt` / 测试 `ShelfnebrisHostTest.kt`。
- 包 B `core/host/inkdragonsblood/`（龙血竭 dragon's blood）：`InkdragonsbloodModel.kt` / `InkdragonsbloodHost.kt` / `InkdragonsbloodStats.kt` / 测试 `InkdragonsbloodHostTest.kt`。
- 包 C `core/host/readingcoenaculum/`（晚读厅 coenaculum）：`ReadingcoenaculumModel.kt` / `ReadingcoenaculumHost.kt` / `ReadingcoenaculumStats.kt` / 测试 `ReadingcoenaculumHostTest.kt`。
- 依赖面：仅 kotlin 标准库 + org.junit；三包互不 import，不 import core/host 其他子包；无 android/androidx/java.io/java.nio/系统时钟/随机数/日志。
- 规模：12 件物理行合计 1437；测试 44 条（A 15 / B 15 / C 14），每包 ≥11；无 @Ignore、无占位断言。

## §契约（判据 ↔ 文件:行）

### 包 A shelfnebris
- 判据① hideThicknessMm 钳到 [0.5, 8]，越界计 clamped：`core/src/main/java/io/legado/app/core/host/shelfnebris/ShelfnebrisHost.kt:115`（`val clamped = raw < HIDE_MIN || raw > HIDE_MAX`），常量 `:26-29`。
- 判据② tanningRounds 钳到 [0, 10]，越界计 clamped：`ShelfnebrisHost.kt:139`，常量 `:32-35`。
- 判据③ suppleness = min(1f, (8f - hideThicknessMm)/7.5f × 0.4f + tanningRounds/10f × 0.6f)，钳到 [0,1]：`ShelfnebrisHost.kt:181-186`（`supplenessOf`），常量权重 `:46-52`。
- 判据④ tanningRounds < 2 → hardened=true，计 hardened：`ShelfnebrisHost.kt:141`、`:188`（`hardenedOf`），阈值 `:55`。
- 判据⑤ 同 hide+tan 重复下发计 idempotent：`ShelfnebrisHost.kt:117`、`:142`（比对基线 prevHide/prevTan）。
- 判据⑥ 三态 Ready/Degraded(有 clamped/hardened)/Empty(未设皮张)/Failed：`ShelfnebrisHost.kt:190-198`（`refreshStage`）。
- Model 不可变快照：`ShelfnebrisModel.kt:14` `NebrisSpec(hideThicknessMm, tanningRounds)`；`:26` `NebrisState(spec, suppleness, hardened)`；事件 `:33` `SetHide/SetTan/Reset`。
- 统计件：`ShelfnebrisStats.kt:12` data class 六项计数；`:21` `snapshot(): Map<String,Int>`；`:31` companion 仅 `val Empty`。

### 包 B inkdragonsblood
- 判据① resinPurity 钳到 [0,1]，越界计 clamped：`core/src/main/java/io/legado/app/core/host/inkdragonsblood/InkdragonsbloodHost.kt:106`，常量 `:26-29`。
- 判据② grinding 钳到 [0,1]，越界计 clamped：`InkdragonsbloodHost.kt:134`，常量 `:32-35`。
- 判据③ crimson = min(1f, resinPurity × 0.8f + grinding × 0.2f)，钳到 [0,1]：`InkdragonsbloodHost.kt:176-179`（`crimsonOf`），权重 `:42-45`。
- 判据④ grinding < 0.2f → grainy=true，计 grainy：`InkdragonsbloodHost.kt:136`、`:182`（`grainyOf`），阈值 `:48`。
- 判据⑤ 同 resin+grind 重复下发计 idempotent：`InkdragonsbloodHost.kt:108`、`:137`。
- 判据⑥ 三态 Ready/Degraded(有 clamped/grainy)/Empty(未设树脂)/Failed：`InkdragonsbloodHost.kt:184-192`（`refreshStage`）。
- Model 不可变快照：`InkdragonsbloodModel.kt:14` `DragonsbloodSpec(resinPurity, grinding)`；`:26` `DragonsbloodState(spec, crimson, grainy)`；事件 `:33` `SetResin/SetGrind/Reset`。
- 统计件：`InkdragonsbloodStats.kt:12` 六项计数；`:21` `snapshot()`；`:31` companion 仅 `val Empty`。

### 包 C readingcoenaculum
- 判据① tiers 钳到 [1,6]，越界计 clamped：`core/src/main/java/io/legado/app/core/host/readingcoenaculum/ReadingcoenaculumHost.kt:108`，常量 `:26-29`。
- 判据② lamps 钳到 [1,48]，越界计 clamped：`ReadingcoenaculumHost.kt:132`，常量 `:32-35`。
- 判据③ comfort = min(1f, tiers/6f × 0.45f + lamps/48f × 0.55f)，钳到 [0,1]：`ReadingcoenaculumHost.kt:174-179`（`comfortOf`），权重 `:42-45`。
- 判据④ lamps > tiers × 12 → glaring=true，计 glaring：`ReadingcoenaculumHost.kt:134`、`:181`（`glaringOf`），倍数 `:48`。
- 判据⑤ 同 tiers+lamps 重复下发计 idempotent：`ReadingcoenaculumHost.kt:110`、`:135`。
- 判据⑥ 三态 Ready/Degraded(有 clamped/glaring)/Empty(未设层数)/Failed：`ReadingcoenaculumHost.kt:186-194`（`refreshStage`）。
- Model 不可变快照：`ReadingcoenaculumModel.kt:14` `CoenaculumSpec(tiers, lamps)`；`:26` `CoenaculumState(spec, comfort, glaring)`；事件 `:33` `SetTiers/SetLamps/Reset`。
- 统计件：`ReadingcoenaculumStats.kt:12` 六项计数；`:21` `snapshot()`；`:31` companion 仅 `val Empty`。

## §查重五层（只针对本单三包名 grep）
- L1 文件名撞车：`git ls-files | grep -Ei 'shelfnebris|inkdragonsblood|readingcoenaculum|nebris|dragonsblood|coenaculum'` → 零命中（开工前复核三包目录零 tracked 件）。
- L2 符号声明撞车：`git grep -nE '(class|object|interface|enum class) (NebrisSpec|NebrisState|DragonsbloodSpec|DragonsbloodState|CoenaculumSpec|CoenaculumState|三个 Host|三个 Stats)'` 全仓 tracked → 零命中。
- L3 跨包 import：本单 12 件 `^import` 仅两类——同包符号 + `org.junit.Assert.*`/`org.junit.Test`；无 core/host 其他子包、无 ui、无平台包。
- L4 三包互引：在 B/C 主件内 grep `Nebris|Dragonsblood|Coenaculum`，剔除各自前缀后 → 零互引。
- L5 近名邻包符号重叠：邻包 `inkdragonblood`（单数）/`shelfnebule`/`shelfnebuly` 清单为 DragonbloodSpec/NebuleSpec/NebulySpec 等；本单为 DragonsbloodSpec/NebrisSpec/CoenaculumSpec，Host/Stats/Mark/Stage 命名逐字不同，无符号重叠。

## §四闸末行（目录级口径；行预算只报不拦）
- 闸 1 纯净度 `check-core-purity.py`（六目录各跑一次，顺序单 python）：main 三件各 `✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖`；test 三件各 `✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖`；六次 rc=0。
- 闸 2 孤儿入口 `check-orphan-entries.py --roots <本单三主目录> --globs '*.kt'`：末行 `ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，rc=1。性质：新核心层尚未在 app/src/main 接线，单测目录不计引用；属未接线常态，留待接线单回扫，不为过闸加白名单。
- 闸 3 行数预算 `check-line-budget.py <本单 12 文件>`：末行 `LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，rc=0；12 件全部 IN-BAND，最大物理行 222（ShelfnebrisHost.kt），远低于 900 硬顶。
- 闸 4 语法预检 S1/S2/S4（自写 /tmp/w544_syntax_check.py，目录级口径，全仓口径留 CI）：末行 `KOTLIN-LINT-W544: PASS（12 个文件，S1/S2/S4 无硬错）`，rc=0。
  - S1 去注释/字符串后 {} () [] 配平；S2 if/while 条件内多余尾逗号；S4 `$ident` 粘连汉字 + 物理行 ≥900。

## §二阶三阶影响 / 反例边界 / 认知成本

### 二阶影响（对相邻模块与用户行为）
- 事件封闭集合与 `stats.snapshot()` 键名是后续壳层接线的稳定契约：观测侧按 `"eventTotal"/"clampedCount"/"hardenedCount"…` 打点，键名或计数口径后续不得改名，否则存量打点静默错位。
- Host 只暴露 `state/stage/reason/lastMark/stats` 只读属性，写入全部收口在 `dispatch`；接线侧若绕过 dispatch 直接改字段，降级置位与幂等基线会失真——这一约束需在接线单复述。
- 三包同构：任一包后续改折算公式，另两包应同步审视阈值与权重是否同类漂移（权重 0.4/0.6、0.8/0.2、0.45/0.55 各自独立，不共享常量）。

### 三阶影响（系统复杂度与长期维护）
- 当前不抽三包公共抽象：三者仅骨架同构、字段与阈值不同，过早抽公共基类会抬高抽象层级与接手成本；待第四件同构包出现再评估。
- Stats 六项计数口径与既有 539 个 host 包对齐，新增包不引入新计数维度，避免观测面膨胀。
- 未来若壳层并发调用 Host，当前实现非线程安全（私有可变状态 + 不可变快照发布）；本单契约为单线程事件循环，并发场景需由接线侧加锁或改消息队列，不在本单内预埋。

### 反例与边界（≥3）
- 边界含等号：厚度 0.5/8、纯度与细度 0/1、层数 1/6、灯位 1/48 恰好落在端点，不计 clamped（测试 `boundary ... are not clamped` 覆盖）。
- 降级阈值均为严格比较：tan=2 不硬化、grind=0.2f 不结粒、lamps=tiers×12 不眩目；只有越界一侧才置降级标记（测试 `two tan rounds stay soft`、`grind at two tenths stays non grainy`、`lamps at ceiling stay non glaring` 覆盖）。
- 未设首字段前缓冲第二字段：stage 仍判 Empty，但第二字段值已落位并参与后续折算；Reset 只清状态、不清累计统计（测试 `... buffered before tiers/resin/hide still reports empty`、`reset returns to empty but keeps accumulated stats` 覆盖）。
- 非有限浮点：A/B 通道收到 NaN/±Inf 落 Failed，Failed 后后续事件走 reject 计数；C 两通道均为 Int，无该入口（见 §新发现问题）。
- 幂等基线：首次下发不计幂等；重复下发与上一次发布的有效规格全等才计 idempotent；Reset 后基线清空，再次下发不算幂等。

### 认知成本
- 三包结构镜像：Model（快照+事件+Mark+Stage）/ Host（迁移器）/ Stats（计数快照）/ Test，读通一件即可类推其余两件；差异仅在私有常量与 `...Of()` 折算私有函数。
- 命名前缀与包名逐字一致（Shelfnebris/Inkdragonsblood/Readingcoenaculum），符号短名 Nebris/Dragonsblood/Coenaculum 只在本包内出现，跨包检索前缀即可定位。
- 刻意保留的复杂度：Mark 枚举五值（PLAIN/CLAMPED/降级标记/REJECTED/INVALID）与 Stage 四态并列，是为对齐既有 host 包契约；INVALID 在 C 暂不触发，保留位而非删除，避免后续扩通道再改枚举。

## §未验证项
- 编译未验证：禁本地编译（gradlew/gradle/javac/kotlinc 一律未跑），类型推断、泛型与浮点重载匹配留待云端 CI。
- 单测未实跑：44 条 @Test 未在 JVM 执行，断言容差 1e-6f；待 CI green-next 回读结果。
- 接线可达性未验证：Host/Stats 在 app/src/main 暂无生产调用方（孤儿闸 FAIL），真机/壳层可达性归后续接线单。
- 浮点求值顺序：折算式两端之和在不同 JVM 指令排布下可能有末位差异，端点用例以 1e-6f 容差兜底。

## §交接
- 后续接线单：经 `dispatch(event)` 发动作，消费 `state/stage/lastMark` 与 `stats.snapshot()`；不要直接改 Host 私有字段。
- 回扫顺序：CI 编译+单测绿 → 壳层接线 → 孤儿闸复跑应转 PASS；若接线后仍报孤儿，再查白名单理由是否写全。
- 避让区：core/host 其他子包、core/text/layout、core/bubble、core/chronicle、core/a2、app/help、assets、既有 docs 均未改动；本单临时脚本在 /tmp，未入仓。

## §新发现问题
- [待观察] 孤儿闸目录级 FAIL：18 个声明在 app/src/main 零外部引用，属新核心层未接线；状态留待接线单回扫，禁止为消红加无理由白名单。
- [已规避] 仓内近名包 `inkdragonblood`（单数，DragonbloodSpec 等）与 `shelfnebule`/`shelfnebuly` 已存在，本单符号逐字避让；后续合并 import 时勿把单数/复数包混用。
- [限制] `readingcoenaculum` 两通道为 Int，无 NaN/Inf 输入入口，Failed 态在当前契约下不可由事件触发；`INVALID` 标记位为对齐枚举契约保留，未删。
- [待 CI] A/B 的非有限浮点用例仅构造 NaN 与正无穷两条，负无穷未单列；若 CI 对符号敏感再补。
- [记录] 本单未触碰 Git 写操作，12 件均为 untracked，交由后续提交流程统一入库。

---
域: core/host/{shelfnebris,inkdragonsblood,readingcoenaculum}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W544 | 新建 12 | 测试 44 条 | 判废 0 | 对照组 0
