# 写码 · highlight 回归 pin2（WB229）

> 段位：A 段写码期（`data_scripts/check-phase.py` 末行 `PHASE: A`）。只新增测试件，不改任何既有生产件 / 测试件；禁编译、禁跑单测、禁 git 写。

## 交付

### 文件清单

| 测试件（app/src/test/java/io/legado/app/ui/highlight/） | 物理行 | 有效行（机检口径） | @Test | 断言条数 | 职责 |
| --- | --- | --- | --- | --- | --- |
| HighlightPin2SpanResolverContractTest.kt | 191 | 132 | 8 | 29 | 补钉 HighlightSpanResolver 跨两条既有区间拆分、多区间覆盖降级、校验前置顺序、撤销多命中与跨章节隔离 |
| HighlightPin2CrossPageContractTest.kt | 158 | 93 | 8 | 18 | 补钉 CrossPageHighlightMerger 恰达条数 / 跨度上限、重复页码取最小页、零宽偏移、收紧自定义上限、枚举与密封结构 |
| HighlightPin2BulkContractTest.kt | 169 | 112 | 7 | 23 | 补钉 HighlightBulkRecolor / HighlightBulkChangeState 原色档非法、合法档封闭集、撤销事件落空态、拒绝态后重落档、枚举与密封结构 |

合计 23 个 @Test、70 条断言；未新增生产类，未改既有文件。

### 被 pin 文件 + 行号 + 断言条数

| 被 pin 源码文件（app/src/main/java/io/legado/app/ui/highlight/） | 钉住的行号与口径 | 对应测试断言 |
| --- | --- | --- |
| HighlightSpanResolver.kt | :99 MAX_SELECTION_LENGTH=500；:126 containsAll；:129 downgraded=matched.any{dominates}；:157 matchedBy 归集；:164 Removed 携全部命中；:174-179 畸形既有；:184 跨段落先于负偏移；:190 负偏移覆盖 start/end；:202 零长度；:231-240 拆分左右残段；:250 章节先于相交判定 | Span 件 29 条 |
| CrossPageHighlightMerger.kt | :68 偏移非法三条件；:75 条数 > 上限拒绝；:95 跨度 > 上限拒绝；:130 重复页码按升序取最小；:112 Merged 直拼 | CrossPage 件 18 条 |
| CrossPageHighlightState.kt | :16 MAX_FRAGMENT_COUNT=20；:22 MAX_PAGE_SPAN=20；:48/:51/:54/:57/:60/:63 六拒绝原因序；:83 Merged；:99 HasGap；:112 Rejected | CrossPage 件内含常量 / 枚举 / 结构断言 |
| HighlightBulkChangeState.kt | :33 MAX_BULK_SIZE=100（沿用 HighlightUndoState.kt:23 先例，兜底口径，不新增口径）；:43-44 VALID_TIER_KEYS 与五档对应；:47 isValidTierKey；:97/:100/:103/:106/:109/:112/:115 七拒绝原因序；:131 Empty；:138 Applied；:153 Rejected | Bulk 件内含常量 / 枚举 / 结构断言 |
| HighlightBulkRecolor.kt | :62 Revert 事件分发；:68 拒绝态视为无既有记录可重落；:112-120 原色档键非法落 TARGET_TIER_INVALID；:137 Applied 携新记录；:151-154 空白态撤销拒绝 | Bulk 件 23 条 |

常量现状只钉既有取值，不新增口径：五档 token 名见 HighlightMark.kt:23-35；批量上限 100 沿用 HighlightUndoState.kt:23。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py <三件>` 末行原文：
  `KOTLIN-LINT: PASS（3 个文件）`
- `python3 data_scripts/check-core-purity.py`（无参全量）末行原文：
  `✓ core 纯净：955 个 .kt 无平台/androidx 与 ui 反向依赖`
- `python3 data_scripts/check-line-budget.py <三件>` 末行原文：
  `LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`
  - W20b 预算：三件测试件机检 R=1（测试类无公开入口 / sealed 分支计入）；有效行 132 / 93 / 112，注释密度 21% / 40% / 30%，均 IN-BAND，溢出 0.31× / 0.22× / 0.27×。
- 顶层查重 `check-top-level-dup.py --files <三件>` 末行原文：
  `TOP-LEVEL-DUP: PASS`
- 顶层查重 `check-top-level-dup.py --new-only` 末行原文：
  `TOP-LEVEL-DUP: PASS`
- 禁 import 机检：三件无 `android.*` / `androidx.*` / `io.legado.app.ui.book.*`；无 `@Ignore`、无 `assertTrue(true)` 占位、无空 `@Test`。

## 未验证项与交接

- 未编译、未跑单测：A 段禁令，编译与单测真值只由云端 C 段 / CI 给出；本单断言未在本机执行过。
- 与 WB209 的边界：WB209 三件为 HighlightPinMarkContractTest（五档枚举 / token）、HighlightPinUndoContractTest（撤销栈）、HighlightPinSpanContractTest（裁决器常量 / 恰达上限 / 上界等于正文长 / 负长度跳校验 / 撤销畸形倒置）；本单 Pin2 三件不重复其分支，只钉上表既有件漏测的裁决 / 合并 / 批量分支。WB180 的 HighlightPriority* 新件不在本单范围。
- 未纳入件（本单三组之外，留待对应单）：HighlightHitResolver / HighlightHitState、HighlightContrastChecker、HighlightStatsAggregator、HighlightTagBinding、HighlightRuleTransferMachine、HighlightUndoMachine、SelectionHandleMachine、HighlightPriorityResolver 及其既有测试；core 域 InkPin2 / LangPin2 属其他槽位。
- 未改 assets 与 data_scripts；git 写一次未做，工作区既有改动（其他槽位落盘件）未触碰。
