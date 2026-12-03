# 写码-annotate-回归 pin2 契约测试（WB220）

## 交付

只新增 3 个测试件，未新增生产类、未改任何既有文件；沿用既有阈值当前取值，本件不引入新语义（W22）。

| 新测试件（core/src/test/java/io/legado/app/core/annotate/） | @Test | 断言条数 | 被 pin 源码文件 + 行号 |
| --- | --- | --- | --- |
| AnnotatePin2MergerContractTest.kt | 8 | 21 | AnnotationMerger.kt:21-22,36,48-50,53,59-63,71,73-77,78,80,123-129,127,166-167,168 |
| AnnotatePin2SearcherContractTest.kt | 9 | 22 | AnnotationSearcher.kt:21-22,52,54,63,68,74,75,85,137-139；AnnotationSearchState.kt:34,42,50 |
| AnnotatePin2ThreadContractTest.kt | 9 | 17 | AnnotationThread.kt:30,112-117,130-135,155,179,215-217,218-221,235-237,238-240,259-269,279 |

合计 26 个 @Test、60 条断言；每件 ≥6，合计 ≥18（DoD 达标）。

### 各件用途

- **AnnotatePin2MergerContractTest**：钉同章区间合并器薄弱分支——负容差归零、空白标识占位回显、作者字典序去重、同区间按标识兜底定序、事件流开段/并入/收尾留痕、跨章首尾相接仍分段、段内起止取极值、同输入幂等。
- **AnnotatePin2SearcherContractTest**：钉批注检索器薄弱分支——关键词两侧空白裁剪后匹配、最短长度等值放行、文本上限等值放行、超限空白标识回 null、引文与笔记双字段分别成片段、无命中回传原始未裁剪词、首条超限条目指认、三项冻结常量、三级键确定序幂等。
- **AnnotatePin2ThreadContractTest**：钉回复线程装配薄弱分支——自指父孤儿、父链成环孤儿、批注作者空、批注时间负、折叠时间窗等值边界、折叠不改摘要、数据不足态回复清单为空、折叠窗常量、逆序入参确定一致。

### W19 查重记录

1. `ls core/src/main/java/io/legado/app/core/annotate`（26 件）与 `core/src/test/java/io/legado/app/core/annotate`（19 件既有测试）。
2. `grep -rn "AnnotatePin2\|AnnotationMerger.*Test\|AnnotationSearcher.*Test\|AnnotationThread.*Test" core/src/test`：仅命中既有行为单测 `AnnotationMergerTest.kt` / `AnnotationSearcherTest.kt` / `AnnotationThreadTest.kt` / `AnnotationThreadAssemblerTest.kt`，无 AnnotatePin2 同名件。
3. 既有三件行为单测主路径覆盖较全但断言不锚源码行号；本单不与之等价，按任务补决策表 pin2 契约件，既有已覆盖主路径不重复钉。
4. WB203 已落 `AnchorRelocatorPinContractTest` / `AnnotationVisibilityPinContractTest` / `AnnotationListGrouperPinContractTest`，本批不重复、不同名；类名统一带前缀 `AnnotatePin2`。

### 与 WB203 的边界 / 未纳入件

- **分工边界**：WB203 钉 AnchorRelocator / VisibilityFilter / ListGrouper 三组；本单只做 AnnotationMerger / AnnotationSearcher / AnnotationThread 三组，入口与状态件均不交叉。
- **未纳入（并行槽位，勿碰）**：`AnnotationFloorReorder` / `AnnotationReorderState` / `AnnotationReplyFolder` / `AnnotationReplyState` / `ExportTemplatePlanner` / `ExportTemplateState` / `ExportVolumeSplitter` / `ExportVolumeState` 等本批新件属并行槽位；`AnnotationThreadAssembler` / `AnnotationThreadState`（六态装配、层级上限、环路径）为另一独立件，本单未钉。
- **口径重叠说明（W22）**：本批三件与既有行为单测同入口、不同视角（既有件钉行为、本件钉行号契约），无第二套口径；无同义双实现并存。
- **Merger 无上上限常量**：合并器不设条目条数 / 区间上限，「上限触顶」分支不适用；Searcher 上限触顶口径（截断留痕）已由既有单测覆盖，本件只补等值边界与超限标识分支。

### W21 阈值口径

阈值均沿用源码既有常量，未自拟数字：容差 `AnnotationMergeState.kt:42 ADJACENT_GAP_TOLERANCE=1`；关键词最短长度 / 文本上限 / 结果上限见 `AnnotationSearchState.kt:34,42,50`；折叠时间窗见 `AnnotationThread.kt:30 MERGE_WINDOW_MILLIS=5*60_000L`。源码常量无规格注释处，pin 注释写「沿用既有实现，不新增口径」。

## 自检

机检末行原文（未改写、未概括）：

- 语法 lint（三新件）：`KOTLIN-LINT: PASS（3 个文件）`
- core 纯净闸（全量）：`✓ core 纯净：937 个 .kt 无平台/androidx 与 ui 反向依赖`
- 顶层查重 `--files`：`TOP-LEVEL-DUP: PASS`
- 顶层查重 `--new-only`：`TOP-LEVEL-DUP: PASS`
- 行数预算：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`

行数预算（check-line-budget.py 实测，W20b：物理行 / 有效行 / 档位 R）：

| 文件 | R | 有效行 | 物理行 | 注释密度 | 溢出比 | 档位 |
| --- | --- | --- | --- | --- | --- | --- |
| AnnotatePin2MergerContractTest.kt | 8 | 123 | 190 | 38% | 0.29× | IN-BAND |
| AnnotatePin2SearcherContractTest.kt | 9 | 117 | 186 | 41% | 0.28× | IN-BAND |
| AnnotatePin2ThreadContractTest.kt | 9 | 115 | 181 | 39% | 0.27× | IN-BAND |

禁令自检：三新件无 `import android.*` / `androidx.*` / `io.legado.app.ui.*`；无 `@Ignore`；无 `assertTrue(true)` 占位；无空体 `@Test`；未反射私有成员，仅调用公开签名；`git status` 无本棒既有件改动。

## 未验证项与交接

- 未本地编译、未跑单测（A 段禁本地编译 / 单测，红绿只认云端 CI）；三件行为真值待 B 段 CI 跑过回填。
- 本单未改任何既有生产件或既有测试；工作区其余未跟踪件属并行槽位产物，本棒未触碰。
- 若 B 段 CI 暴露断言与实现不符，以源码既有行为为准修测试，不得反向改生产件迁就测试。
- 报告行数：本文件物理行未超 120 行；R 值与 LINE-BUDGET 末行见上表与自检节。
