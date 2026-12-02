# 写码 · highlight 高亮统计与导出摘要状态机（WB92）

> ANCHOR-ACK
> 1) 任务首行：WB92 写码-highlight-高亮统计与导出摘要状态机，只新增纯 Kotlin 文件与单测。
> 2) 仓库：/home/user/Doubao/chats/38458037797886210/落文；必读 docs/机制-子代理必读-写码期.md；目标目录 app/src/main/java/io/legado/app/ui/highlight/。
> 3) 第一步命令：`cd /home/user/Doubao/chats/38458037797886210/落文 && python3 data_scripts/check-phase.py`，末行 `PHASE: A`。

## 交付

结论：新增高亮统计与导出摘要纯函数状态机三件。W19 三查：`HighlightStats` / `高亮统计` / `Summary` 在 app、core 主源码零命中同域实现；近义名 `Aggregat/aggregate/统计/总条数/字符数` 命中件均为阅读时长统计、批注分组导出、夹层归组等异域件（见冲突矩阵），非撞车止损。

| 文件（绝对路径） | 物理行 | 作用 |
| --- | --- | --- |
| /home/user/Doubao/chats/38458037797886210/落文/app/src/main/java/io/legado/app/ui/highlight/HighlightStatsState.kt | 131 | 条目模型（书 id、色档键、标签集、字符数）+ 按色档 / 按标签汇总模型 + 三态 sealed（已汇总 / 空集 / 拒绝）+ 两类事件 + 色档键白名单对象。 |
| /home/user/Doubao/chats/38458037797886210/落文/app/src/main/java/io/legado/app/ui/highlight/HighlightStatsAggregator.kt | 122 | 纯函数机：逐条校验、按色档键与标签分别聚合条数与字符数、总量守恒、字典序稳定输出、同输入幂等、事件归约。 |
| /home/user/Doubao/chats/38458037797886210/落文/app/src/test/java/io/legado/app/ui/highlight/HighlightStatsAggregatorTest.kt | 325 | 19 个 @Test，覆盖派单清单全部主路径与边界分支。 |

- 测试数：19（≥16）；报告路径：本件 `docs/写码-highlight-统计与导出摘要-20261202.md`（主路径未被占用，未切换备用名）。
- 职责数 R（W20b）：状态件 R = 公开类型 6（条目 / 色档分面 / 标签分面 / 汇总模型 / 拒绝枚举 / 白名单对象）+ sealed 分支 5（状态 3 + 事件 2）；机件 R = 公开入口 2（summarize / reduce）+ 关键私有不变量 1（firstRejected 逐条校验序）。脚本估 R：state 6 / aggregator 2 / test 1；三件均 IN-BAND，有效行未超本档上限 ×1.10，无需拆件说明。

### 阈值锚定（W21）

- 色档键白名单五键：取自既有 `app/src/main/java/io/legado/app/ui/highlight/HighlightMark.kt` 枚举常量名——`:23` KEY_POINT（text-accent）、`:26` GOLD_MARK（brand-gold）、`:29` COPPER_TAG（brand-copper）、`:32` SECONDARY（text-secondary）、`:35` LIGHT_NOTE（text-tertiary）；色 token 冻结表见 `docs/契约-设计token.json:150`（text-accent）、`:172`（brand-gold）、`:194`（brand-copper）、`:107`（text-secondary）、`:129`（text-tertiary）。本件只认枚举名，不另立档位、不自造键名。
- 条数 / 字符数上限：规格无条目。已 grep `docs/落文-规格切片/` 全部 27 片，无高亮统计条数上限或字符数阈值条目。兜底理由：导出摘要头部需全量对账，分面一旦截断即破坏「总条数 / 总字符数 = 各色档之和」的守恒口径，故本件不设截断上限；若 B 段规格补条目，回填常量并补 Capped 分支与对应边界测试。

### 冲突矩阵（W22，同包既有件只读未改）

| 既有件路径 | 既有职责 | 本件口径 | 差异 / 建议裁决 |
| --- | --- | --- | --- |
| app/.../highlight/HighlightMark.kt | 五档标记定义、互斥与优先级、色 token 名 | 白名单键名来源，只读取枚举名做合法性校验 | 无重叠；档位定义仍归 HighlightMark。 |
| app/.../highlight/HighlightHitResolver.kt、HighlightHitState.kt | 跨章检索命中定位与片段摘要 | 不产出命中区间与摘要，只做计数汇总 | 无重叠；检索定位仍归命中解析器。 |
| app/.../highlight/HighlightTagBindState.kt、HighlightTagBinding.kt | 高亮↔标签↔笔记绑定关系、复用冲突 | 只消费标签集做分面计数，不改写绑定关系 | 无重叠；绑定裁决仍归绑定机。 |
| app/.../highlight/HighlightRuleTransferMachine.kt、HighlightRuleTransferState.kt | 规则导入逐条校验、重名合并与导出令牌 | 不做规则迁移校验与摘要令牌 | 无重叠；规则链路仍归迁移机。 |
| app/.../highlight/HighlightSpanResolver.kt、SelectionHandleMachine.kt | 渲染跨度解析、选区手柄拖动 | 不碰区间偏移与手势 | 无重叠。 |
| core/.../annotate/AnnotationExport.kt | 批注摘录按书章 / 时间 / 标签组织导出正文与 Markdown | 只产导出摘要头部的条数 / 字符数合计，不渲染正文片段 | 部分邻近：标签分组口径接线时由 B 段对账，避免两套标签归一规则分叉。 |
| core/.../annotate/AnnotationListGrouper.kt、HighlightLayerGrouping.kt | 列表分组排序截断、显隐夹层归组 | 不做列表组织与显隐归层 | 无重叠。 |
| core/.../compute/ReadingStatsAggregator.kt、core/stats/* | 会话阅读时长 / 字数 / 进度统计 | 只管高亮条目按色档 / 标签的条数与字符数 | 无重叠；阅读量统计仍归 stats / compute 域。 |

### 口径备忘

- 守恒：`totalCount` 恒等于各色档 `count` 之和，`totalChars` 恒等于各色档 `charCount` 之和；标签分面因一条多标签重复计入，不参与条数守恒对账。
- 标签归一：逐条 `trim` 后纯空白标签不入标签分面；同一条内标签去重；标签分面按标签名字典序稳定输出，不依赖集合遍历序。
- 拒绝三分支（均带原因与人读明细，非法键名原样带回，不静默归入兜底档）：`BLANK_BOOK_ID`（书 id 去空白为空）、`NEGATIVE_CHAR_COUNT`（字符数为负）、`INVALID_TIER_KEY`（键不在白名单）；校验按条目顺序，首条畸形整体拒绝。
- 字符数 0 合法（占位空选）；空输入批次落空集态，不产分面与总量。

## 自检

机检末行原文（未改写、未概括）：

```
KOTLIN-LINT: PASS（3 个文件）
✓ core 纯净：757 个 .kt 无平台/androidx 与 ui 反向依赖
LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）
```

- 逐件预算输出：`HighlightStatsState.kt standard R=6 有效=48 物理=131`；`HighlightStatsAggregator.kt light R=2 有效=79 物理=122`；`HighlightStatsAggregatorTest.kt test R=1 有效=256 物理=325`。
- 新件 import 仅测试侧 `org.junit.*`；两个主件零 import（同包类型直接引用）；无 `android.*` / `androidx.*` / `io.legado.app.ui.*` 反向依赖。

## 未验证项与交接

- 未本地编译、未跑单测（A 段禁本地编译 / 禁跑 gradle）；编译与单测红绿只由云端 C/B 段判，断言已按主路径 + 边界分支写全。
- 本件未接 ViewModel / 导出头部装配 / 持久化；事件入口 `HighlightStatsAggregator.reduce` 与 `summarize` 留待 B 段接线。
- 标签归一目前只做 `trim` + 去空白，未做别名 / 大小写归并；若产品口径要求标签别名合并，归 B 段或调度层定夺，标签分面结构已保留扩展面。
- 与 `AnnotationExport` 的标签分组口径邻近，接线时需对账一套标签归一规则，避免双口径分叉（见冲突矩阵）。
- 未做 git 写操作；同包既有件零改动；另槽在飞件未触碰。
