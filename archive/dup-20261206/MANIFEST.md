# 重复实现封存区 · 2026-12-06

原则：**只封存，不删除**。下列实现全部保留在仓库内，仅移出编译源集（`archive/` 不在 sourceSets 内），原目录树、原包声明、原文件内容一字未改。等后期验收子代理按「最优实现」逐条选判，选中即复原并接线上层，落选者继续留档。

## 一、封存清单（20 个 .kt）

### A. 分页 / 断行 / 度量（15 件）
原路径：`core/src/main/java/io/legado/app/core/paginate/{measure,pager,flow}/`（12 件，579 行）+ `core/src/test/java/io/legado/app/core/paginate/`（3 件，458 行，48 条 @Test）
封存理由：与既有排版层三包功能重叠，且出现重复类名 `Paginator`、`MeasureStats`。
对照既有候选（均已在库、已在编译）：
- `core/text/layout/linebreak/`：LineBreaker、BreakRules、HangPolicy、GlyphMetrics、BreakStats（断行与避头尾）
- `core/text/layout/measure/`：MeasureSpec、CharRange、LineAudit、LineAuditor、RankFix、MeasureStats（字宽与行审计）
- `core/text/layout/paginate/`：Paginator、PageBox、PagedLine、PagedInput、PageInsets、FlowMapping、PaginationStats（分页与跨页映射）
选判要点：① 是否支持注入式字宽度量（封存件 CharMetrics 为接口，既有为 GlyphMetrics 数据类）；② 字号变化保位置（封存件 RebuildPlanner 按页首行折算，既有 FlowMapping 口径需核对）；③ 标点避头尾规则覆盖度（既有 HangPolicy 是否已含开闭引号、破折号、省略号）；④ 测试条数与断言强度（封存件 48 条）。

### B. 书签 / 高亮（5 件）
原路径：`core/src/main/java/io/legado/app/core/reading/mark/`（4 件，162 行）+ `core/src/test/java/io/legado/app/core/reading/mark/MarkTest.kt`（14 条 @Test）
封存理由：书签高亮链在库内已有 8 个包，本件为第 9 份。
对照既有候选：
- `core/text/layout/bookmark/`：Mark、BookmarkStats、Undo（书签模型与撤销）
- `core/text/layout/mark/`：MarkSpan、MarkStyle、MarkSplit、MarkPlacer、MarkAvoid（渲染带与避让）
- `core/text/layout/excerpt/`：Mark、MarkDedup、MarkMerge、MarkSort（摘录合并排序）
- `core/annotate/`：BookmarkCluster、HighlightLayerGrouping
- `core/note/`：HighlightIntervalResolver
- `core/host/bookmarkmark/`、`core/host/syncmark/`：状态机与同步模型
选判要点：① 区间合并语义（封存件 Highlight.merge 取前者颜色、批注去重拼接，是否优于 excerpt/MarkMerge）；② 存储契约是否独立成接口（BookmarkStore，便于换落库实现）；③ 半开区间与起点升序查询（MarkQuery）。

## 二、未封存、登记待选判（仍在编译源集内）

以下几组为「部分重叠」，未整体移动，避免打断既有同包其他件；验收期按类逐个选判：
- `core/search/{index,query,service}`（F04，12 件）↔ 既有 `core/search/` 根部 AhoCorasick、QueryNormalizer、SearchHistoryPlanner、SearchRecallRanker、HitSnippetCutter、SearchPaging 与 `suggest/` 5 件
- `core/stats/{model,aggregate,milestone}`（F05，12 件）↔ 既有 `core/stats/` 根部 ReadingStreak2、WeeklyReadingAccumulator、ReadingHeatmapBinner、ReadingEtaEstimator 等 7 件
- `core/settings/{model,store,sync}`（F07，12 件）↔ 既有 SettingDependencyResolver、SettingsMigrationArbiter、SettingsSearchIndex
- `core/reading/{model,session}`（F02，8 件）↔ 既有 `position/`、`notes/`
- `core/source/{rule,clean,merge}`（F08，12 件）↔ 既有 `core/rule/`（F08 自报不冲突，待核）
- `core/importer/{model,queue,runner}`（F06，12 件）↔ 既有 ChapterSplitRules、ImportChunkPlanner

## 三、复原方法（选中后一条命令回源）

`git mv archive/dup-20261206/core/src/main/java/io/legado/app/core/<包> core/src/main/java/io/legado/app/core/<包>`
测试件同法从 `archive/dup-20261206/core/src/test/...` 移回。文件内容自首次落盘后未再改动，行数快照见 A、B 两节。

## 四、流程纠正

- 派单前必做概念清点：`ls core/src/main/java/io/legado/app/core/<概念>/` 并列出既有类名，与本单计划类名比一遍；重叠即改派「选判/接线」单，不新造。
- 任何删除动作一律不执行；重复件只能进本封存区，等验收子代理裁决。
- 报告必带 `DUP:` 行，写明与哪个既有包重叠、如何让行。
