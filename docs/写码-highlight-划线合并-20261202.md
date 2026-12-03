# WB330 写码 · highlight 划线批注合并与相邻区间归并判定

## 交付

ANCHOR-ACK：

1. WB330 写码-highlight-划线批注合并与相邻区间归并判定。
2. 仓库 `/home/user/Doubao/chats/38458037797886210/落文`，目标 `app/src/main/java/io/legado/app/ui/highlight/`。
3. 首步 `cd 仓库 && python3 data_scripts/check-phase.py`，末行：`PHASE: A（A 段）｜必读 4 件齐=Y｜本段禁用件=docs/机制-子代理必读.md`。

结论：W19 三查既有件不等价，落码三件（纯 Kotlin 状态机 + 单测，未改任何既有入库件）。

- `/home/user/Doubao/chats/38458037797886210/落文/app/src/main/java/io/legado/app/ui/highlight/HighlightMergeState.kt`（物理 203 / 有效 69）：区间数据、合并段模型、`Merged / Separate` 裁决面与顶层 `HighlightMergeRejected` 拒绝密封面、四类原因码、阈值集中表。
- `/home/user/Doubao/chats/38458037797886210/落文/app/src/main/java/io/legado/app/ui/highlight/HighlightMergePlanner.kt`（物理 136 / 有效 99）：`(区间列表, 间隙容差, 区间上限) → 合并计划裁决` 纯函数；前置校验、确定性定序、同章同色贪心成段、段内归集；无 IO、不改入参、不原地排序入参本身。
- `/home/user/Doubao/chats/38458037797886210/落文/app/src/test/java/io/legado/app/ui/highlight/HighlightMergePlannerTest.kt`（物理 356 / 有效 265）：20 个 `@Test`。

W19 三查记录（grep `highlight / annotate / range / merge / Planner / Plan` 后逐件读正文）：

- `ui/highlight/CrossPageHighlightMerger.kt` + `CrossPageHighlightState.kt`：跨页片段按页码连续 / 缺口页裁决，口径是页码连续性，无章节维度、无颜色维度。不等价。
- `core/annotate/AnnotationMerger.kt` + `AnnotationMergeState.kt`：同章相邻 / 重叠并入、跨章不并、负偏移 / 倒序拒绝已覆盖；但 `AnnotationNote` 无颜色字段，「异色不合并」未实现；入口无条数上限参数，「区间数超上限拒绝」未实现。不等价。
- 全仓 grep 无 `HighlightMergeState / HighlightMergePlanner / HighlightSpanInterval / HighlightMergedSegment / HighlightMergePlan` 同名顶层类型；同包顶层名避让通过。

五条规则落点：相邻同章同色并入（`interval.start ≤ segmentEnd + tolerance`）；跨章不合并（章节不同 flush 另起）；起止为负拒绝（`IntervalNegative`）；起 > 止拒绝（`IntervalReversed`）；颜色不同不合并（色档不同 flush 另起）。

W21 常量锚定：

- `DEFAULT_GAP_TOLERANCE = 1`（兜底：规格未单列划线区间合并容差；参考 `docs/落文-规格切片/落文-原文-04-八项新功能.md:206-207` 区间 `[0,120]`、`[120,280]` 首尾相接，字符偏移切分边界存 ±1 误差，留 1 字符松量）。
- `MAX_INTERVAL_COUNT = 20`（兜底：规格无条目；参考同包 `CrossPageHighlightState.kt:16` `MAX_FRAGMENT_COUNT = 20` 同档）。

W22 冲突矩阵：

- `core/annotate/AnnotationMerger.kt`：面向批注，段内归集作者与笔记；本件面向划线区间，多颜色维度与条数上限，不回查作者 / 笔记。建议 B 段裁决：同章相邻判定是否抽公共内核，避免两套区间比较口径漂移。
- `ui/highlight/CrossPageHighlightMerger.kt`：跨页页码连续性裁决；本件同章字符区间相邻归并，分域不重叠。
- 待裁决：异色区间在重叠时是否需要优先级压盖（本件口径为各自成段、不压盖）；若产品要求高优色档压过低优，需 B 段另补规则单。

六类边界落点：区间列表空 → `EmptyIntervals`；起止为负 → `IntervalNegative`；起大于止 → `IntervalReversed`；章节不同 → 确定序另起段；重叠但颜色不同 → 确定序另起段；区间数超上限 → `OverLimit`。拒绝面禁 `null`，全部带原因码与人读明细。

## 自检

机检末行原文（未改写、未概括）：

- `python3 data_scripts/kotlin-syntax-lint.py <三件>`：`KOTLIN-LINT: PASS（3 个文件）`
- `python3 data_scripts/check-core-purity.py`（无参全量）：`✓ core 纯净：997 个 .kt 无平台/androidx 与 ui 反向依赖`
- `python3 data_scripts/check-line-budget.py <三件>`：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`
- `python3 /home/user/.doubao/agent_mode/workspace/check-top-level-dup.py --files <三件>`：`TOP-LEVEL-DUP: PASS`
- `python3 /home/user/.doubao/agent_mode/workspace/check-top-level-dup.py --new-only`：`TOP-LEVEL-DUP: PASS`
- `python3 data_scripts/check-test-source.py <测试件>`：`ERROR=0 WARN=0`
- `python3 data_scripts/check-test-assert-truth.py <测试件>`：`TEST-ASSERT-TRUTH: PASS（扫描 1 个测试文件，REFLECT/RAWSOURCE/EMPTYASSERT 三类 0 命中）`

复核：三件零 `import android.* / androidx.*`；测试仅 `org.junit`；无 `@Ignore`、无 `assertTrue(true)`；`@Test` 实测 20 个；无 `companion object`、无 CJK 单字 Char 字面量、无 Byte 混算；集合字面量带元素类型；`when` 分支一律 `->`；注释成对闭合。

预算（W20b）：State R=2（light）有效 69 / 物理 203；Planner R=1（light）有效 99 / 物理 136；Test R=20 有效 265 / 物理 356；三件 IN-BAND，合计物理 695 ≤ 硬顶 900。

## 未验证项与交接

- 未本地编译、未跑单测（A 段禁令：未跑 gradle / kotlinc / javac）；20 个 `@Test` 红绿只由云端 CI 与 B 段判定。
- 本件为纯裁决内核，尚未接阅读页视图 / 仓储层；区间来源、成段后的展示分组与落库归 B 段接线单。
- 异色重叠不压盖为本件确定序（规格未载重叠色档取舍）；若产品要求按 `HighlightMark.priority` 压盖，B 段改分组口径即可。
- 必读三件按工作树现行正文阅读；指纹 sha 核对留主控。
- 本单仅落 highlight 划线归并三件；工作区其他会话的改动未触碰、未回滚；未执行任何 git 写操作（含 `git status`）。
