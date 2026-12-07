# 写码-W684 批单 · 摘注侧栏：槽位分配 / 引线锚点 / 同类堆叠（2026-12-07）

## 一、交付（12 main + 3 test，全新建，未改 / 删既有件）

- 槽位分配 `core/src/main/java/io/legado/app/core/notesidebar/slot/`：`SideNote.kt`（候选项落位模型：章 / 页 / 落点 / 身份 / 类别 / 入参时刻）、`SideSlot.kt`（分配后槽位：收纳清单、计数恒等、降级标记）、`SlotReport.kt`（处置计数 + `SlotTrace` 留痕条目）、`SlotPlanner.kt`（脏项剔除 → 判重 → 同章并枚 → 确定性排序 → 容量内分配 / 超容量并入末位降级计数槽）。
- 引线锚点 `core/src/main/java/io/legado/app/core/notesidebar/anchorline/`：`LineAnchor.kt`（锚定请求：槽位序 / 身份 / 目标行中线 y）、`AnchorResult.kt`（避让钳制后落点与三类处置标记）、`AnchorReport.kt`（钳制 / 避让计数 + `AnchorTrace` 留痕）、`AnchorResolver.kt`（边界钳制 → 相邻间距避让 → 越界回钳；边界倒置压单线；浮点容差 1e-6f 注释说明）。
- 同类堆叠 `core/src/main/java/io/legado/app/core/notesidebar/stack/`：`StackEntry.kt`（候选条目模型）、`StackGroup.kt`（同类堆叠：保留清单、截断标记、计数恒等）、`StackReport.kt`（截断 / 剔除计数 + `StackTrace` 留痕）、`StackGrouper.kt`（脏项剔除 → 类别归一 → 判重 → 同类并组 → 组内时刻→落点→id 排序 → 上限截断逐条留痕）。
- 单测 `core/src/test/java/io/legado/app/core/notesidebar/`：`slot/SlotPlannerTest.kt`、`anchorline/AnchorResolverTest.kt`、`stack/StackGrouperTest.kt`。

## 二、自检

- 违禁词复核：15 文件 `android` / `androidx` / `java.io` / `java.nio` / `java.time` / `kotlinx` / `coroutines` / `Random` / `currentTimeMillis` / `println` / `Logger` / `System.` 0 命中；main 无 import，纯 JVM，时刻一律 `nowMs:Long` 入参，不读钟 / 网 / 文件 / 设备。
- 断言按调用点计数（不含 import 行）：slot 32、anchorline 32、stack 26，三包均 ≥11；无 `@Ignore`、无空断言；测试仅用 `org.junit.Test` + `Assert.*`。
- 每条规则附「为什么 / 适用条件」注释；只新增，未改既有件，未跑 git 写操作与本地编译。

## 三、边界口径与交接

- 槽位：章序 / 页号 / 落点 <0、noteId 空白剔除留痕；同 id 保留首现；同章并枚可关；容量 <1 回落缺省 8；溢出注记并入末位一枚降级计数槽，逐条留痕不丢身份。
- 锚点：目标越上下内距钳制并标记；相邻间距不足向下推让，推让越下界回钳并留痕；内距倒置压单线位；几何仅线性加减，容差吸收 0.1+0.2 类浮点抖动，不参与取整 / 哈希。
- 堆叠：kind 空白不归脏，归一默认类并留痕；组内时刻升序 → 落点升序 → id 升序；每组超上限截断，堆叠标 truncated，被截条目进报告留痕。
- 二阶 / 三阶：本批只出纯规则结果与留痕，视图落位、面板展开、持久化回显归接线层另单；新增类别 / 容量 / 间距只改策略常量与入参，内核算法不动。

## 四、DUP 同名符号隔离

- 新包 FQN 全在 `io.legado.app.core.notesidebar.{slot,anchorline,stack}.*`；与既有 `io.legado.app.core.annotfold.rangespan.*`（FoldSpan/SpanPolicy/SpanReport/FoldSpanMerger）、`.annotfold.foldmark.*`（FoldMark/FoldBadge/BadgeReport/BadgeAggregator）、`.annotfold.summary.*`（FoldSummary/SummaryPolicy/SummaryReport/SummaryDistiller）、`io.legado.app.core.cardpost.{colophon,layout,quote}.*` 同概念件按 FQN 隔离。
- 另与既有 `io.legado.app.core.notes.group.*`（NoteGroup/GroupByKind/GroupStats/GroupDiff）、`io.legado.app.core.annotate.*`（BookmarkCluster/HighlightLayerGrouping/AnchorRelocator/AnnotationAnchor）、`io.legado.app.core.note.HighlightIntervalResolver` 互不 import、互不引用；反向亦不引用。

## RECEIPT / CI / OUT

- RECEIPT：W684 | 新建 15 | 测试 90 断言 | 判废 0 | 对照组 0
- CI：禁本地编译，未跑 gradlew / gradle / javac / kotlinc；单测未执行，真值留云端 CI。
- OUT：12 main + 3 test 路径见第一节；批单 `docs/写码-W684-批单-notesidebar-20261206.md`。缺口出处：docs/清点-功能面总账-20261207复算.md（摘录卡片面 2/165、高亮标注面 89/1662）。
