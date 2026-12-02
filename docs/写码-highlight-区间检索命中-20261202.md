# 写码-highlight-区间检索命中（WB32）

## 交付

- `app/src/main/java/io/legado/app/ui/highlight/HighlightHitState.kt`（物理 130 行 / 有效 52 行）：跨章高亮检索命中状态机纯模型。含命中条目 `HighlightHit`（章节索引、起止偏移、五档档位、片段摘要）、输入源 `HighlightHitSource` / `HighlightSpanCandidate`、事件 `HighlightHitEvent`（提交查询 / 下一条 / 上一条 / 清空）、sealed 状态 `HighlightHitState`（空查询 / 检索中 / 有命中 / 无命中 / 上限截断 / 拒绝）与拒绝原因枚举。
- `app/src/main/java/io/legado/app/ui/highlight/HighlightHitResolver.kt`（物理 193 行 / 有效 125 行）：纯函数裁决器。查询串 trim+lowercase 后大小写不敏感包含匹配；同章同起止重叠去重、按五档优先级取高；负偏移 / 起≥止 / 上界超正文长度整体拒绝；命中超 `MAX_HITS` 截断标 `Capped`；上下条定位首尾不越界；空查询不触发检索；同输入幂等；`reduce` 按事件归约状态。
- `app/src/test/java/io/legado/app/ui/highlight/HighlightHitResolverTest.kt`（物理 372 行 / 有效 278 行，23 个 `@Test`）：覆盖大小写不敏感命中、重叠去重取高档、不同起止保留、三类非法区间拒绝、上限截断与截断计数、上下条定位、首尾不越界、空查询 / 纯空白、超长拒绝、无命中、幂等、单命中、跨章排序、摘要回传、事件归约。

### 预算（W20b）

- 档位：裁决器标准件 R=5（公开入口 `search` / `reduce` / `next` / `previous` / `searching`）；状态模型件 R=10（sealed 分支 6 状态 + 4 事件，纯数据声明，有效行 52）。单测有效 278 行，落在标准件 200–420 区间；三件脚本估算均 IN-BAND，无溢出申辩。
- 阈值锚点（W21）：
  - `MAX_HITS = 200`：兜底——任务书指定 200，规格切片未单列检索命中条数；量级对齐 WB18 `app/src/main/java/io/legado/app/ui/highlight/HighlightRuleTransferMachine.kt:25` 的 `MAX_ENTRIES = 200`。
  - `MAX_QUERY_LENGTH = 60`：兜底——规格未单列检索词长度；对齐同应用文本录入口径 `app/src/main/java/io/legado/app/ui/dict/DictLookupState.kt:77` 的 `MAX_QUERY_LENGTH = 60`。
  - `SNIPPET_CONTEXT_CHARS = 12`：兜底——规格未给摘要窗宽；对齐 `core/src/main/java/io/legado/app/core/search/HitSnippetCutter.kt:46` 的 `DEFAULT_MERGE_GAP_CHARS = 12`。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/highlight/HighlightHitState.kt` 末行原文：`KOTLIN-LINT: PASS（1 个文件）`
- `python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/highlight/HighlightHitResolver.kt` 末行原文：`KOTLIN-LINT: PASS（1 个文件）`
- `python3 data_scripts/kotlin-syntax-lint.py app/src/test/java/io/legado/app/ui/highlight/HighlightHitResolverTest.kt` 末行原文：`KOTLIN-LINT: PASS（1 个文件）`
- `python3 data_scripts/check-core-purity.py` 末行原文：`✓ core 纯净：668 个 .kt 无平台/androidx 与 ui 反向依赖`
- 两个主件 `import` 为空（同包引用 `HighlightMark` 等无需导入）；单测仅引 `org.junit`；`android.*` / `androidx.*` / `io.legado.app.ui.*` 命中 0。

## 未验证项与交接

- 编译与单测未本地执行（禁本地编译红线），真值待 C 段编译闸、C2 单测闸复验。
- W22 同义实现冲突矩阵：
  - `core/src/main/java/io/legado/app/core/note/HighlightIntervalResolver.kt`（W174）：同章既有标记区间的重叠 / 相邻 / 包含几何裁决内核，不做查询串匹配、不跨章排序、不做上下条定位；分层为 core/note 着色段序列。本件为 ui/highlight 检索命中集合与定位，口径不同，未改动其文件。
  - `core/src/main/java/io/legado/app/core/search/HitSnippetCutter.kt`：给定命中偏移列表切片段与片内高亮区间，不产出跨章命中集合、不维护当前定位；本件摘要窗仅取周边上下文，片段切窗规则未复用。
  - `core/src/main/java/io/legado/app/core/compute/SearchHitRanker.kt`：召回相关度排序；本件排序键固定为章节索引升序 + 同章偏移升序，不做相关度加权。
  - `app/src/main/java/io/legado/app/ui/map/globe/astro/data/RegionHitResolver.kt`：地球仪地理区域拾取，与文本区间检索无关，仅同名 `Hit` 后缀。
  - 建议裁决人：B 段接线时核定本件与 core/note 区间内核是否合并为一套几何规则；本件未越界改动上述任何文件。
- 检索输入以「已落档候选区间 + 章节正文」为宇宙；查询串在区间内文本上做包含匹配，未做全书全文扫描，全文召回归 core/search 链路。
- 档位口径沿用 WB01 `HighlightMark` 五档，未新增档位；`HighlightHitRejectReason.EMPTY_QUERY` 保留给事件归一层显式报错，检索入口空白查询统一落 `EmptyQuery` 态。
- 状态机尚未接阅读页检索框与跳转链路；`Searching` 过渡态供外层异步编排占位，纯函数入口直接出终态。
