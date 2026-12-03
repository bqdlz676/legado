# WB144 同一高亮跨页片段合并状态机 · 写码回执（2026-12-02）

## 交付

新增三件纯 Kotlin（只做模型与纯函数裁决；无 android/androidx/ui 反向 import）：

1. `app/src/main/java/io/legado/app/ui/highlight/CrossPageHighlightState.kt`
   物理 129 / 有效 41 行。页片段模型（页码、段内起止偏移、原文）、拒绝原因枚举（6 类）、三态 sealed（已合并携带合并文本与页码跨度 / 有缺口携带缺口页码清单 / 拒绝携带原因码与人读明细）与事件 sealed；阈值集中在 `CrossPageHighlightLimits`。
2. `app/src/main/java/io/legado/app/ui/highlight/CrossPageHighlightMerger.kt`
   物理 154 / 有效 95 行。纯函数合并器：空集 / 页码非正 / 偏移非法 / 条数超限 / 同页多片 / 跨度超限分别拒绝；确定性键升序归一；相邻页码连续首尾直拼，不连续列出缺口页码；同输入幂等、结果确定、不依赖 hash 序。
3. `app/src/test/java/io/legado/app/ui/highlight/CrossPageHighlightMergerTest.kt`
   物理 305 / 有效 236 行，20 个 `@Test`。

### 预算（W20b）

- R 值：`CrossPageHighlightState.kt` R=5（sealed 状态 3 分支 + sealed 事件 1 分支 + 模型/阈值公开入口 1），标准件档；`CrossPageHighlightMerger.kt` R=4（公开入口 transition/merge 2 + 私有不变量 duplicatePage/collectMissingPages 2），标准件档；测试 R=1。
- 实测：主件有效 41 + 95 行（职责收敛为模型定义与校验/拼接编排，无可再拆模块，不压注释凑行）；单测有效 236 行（200–420 档内）；合计有效 372，未触硬顶 900。三件 `check-line-budget.py` 均判 IN-BAND，溢出比 0.08× / 0.30× / 0.56×，≤1.10 免申辩。

### 常量锚点（W21）

- `MAX_FRAGMENT_COUNT = 20`：兜底。`docs/落文-规格切片/` 各切片与 `docs/落文-原文/落文-原文-04-八项新功能.md` 均未单列同一高亮跨页的片段条数上限（grep「片段数 / 片数 / 跨度 / 页数上限」零命中）；取值理由：一条选区跨页的常见量级远低于规则贴入，超出整批拒绝、不截断后段，参考同包先例 `app/src/main/java/io/legado/app/ui/highlight/HighlightRuleTransferMachine.kt:25`（`MAX_ENTRIES = 200`）下调至 20。
- `MAX_PAGE_SPAN = 20`：兜底。规格无条目；取值理由：同一高亮极少跨越 20 页以上，闭区间页数 = 末页 - 首页 + 1 超出即整批拒绝，与片段数上限同档。
- 偏移口径参照 range 样例 `docs/落文-原文/落文-原文-04-八项新功能.md:206`（`"range": [0, 120]`）与 `:207`（`"range": [120, 280]`）：段内起点含、终点不含，字符偏移 0 起始。

## 自检

机检命令与末行原文：

- `python3 data_scripts/kotlin-syntax-lint.py <三个新文件>`（rc=0）：
  - `KOTLIN-LINT: PASS（3 个文件）`
- `python3 data_scripts/check-core-purity.py`（无参全量）：
  - `✓ core 纯净：833 个 .kt 无平台/androidx 与 ui 反向依赖`
- `python3 data_scripts/check-line-budget.py <三个新文件>`：
  - `CrossPageHighlightState.kt  standard R=4  有效=41  物理=129  注释密度=173% 溢出=0.08×  IN-BAND`
  - `CrossPageHighlightMerger.kt  light    R=2  有效=95  物理=154  注释密度=48%  溢出=0.30×  IN-BAND`
  - `CrossPageHighlightMergerTest.kt  test     R=1  有效=236 物理=305  注释密度=6%   溢出=0.56×  IN-BAND`
  - `LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`

禁项复核：三件无 `import android.*` / `androidx.*` / `io.legado.app.ui.*`（测试仅引 `org.junit.*`）；无 `@Ignore`；未删既有测试；未改同包既有文件（WB09/17/72/92/103/128 件只读未碰）；未跑编译 / 单测 / git 写命令。

## 未验证项与交接

- 未本地编译、单测未执行（禁本地编译红线）；编译与单测红绿只认云端 CI，本单不声称通过。
- 本单只做片段归并裁决：缺口页回填、落库写入、导出/摘录与 UI 提示均留待外层接线；机器不读时钟、不接持久化、不碰排版引擎。
- W19 三查结论：`ui/highlight` 与 `core/annotate` 下无跨页高亮片段合并的等价实现；既有 `HighlightSpanResolver` 是章内区间命中裁决，`HighlightUndoMachine` 是删除历史栈，均不做按页码连续性拼段。
- W22 同义实现冲突矩阵：

| 既有件 | 既有口径 | 本件口径 | 逐项差异 | 建议裁决 |
| --- | --- | --- | --- | --- |
| `core/src/main/java/io/legado/app/core/annotate/AnnotationMerger.kt:24` | 同章相邻 / 重叠批注区间折成合并段，跨章各自成段；段内归集作者与笔记 | 同一高亮的各页片段按页码连续性核对、首尾直拼 | 归并轴不同：既有按章节 + 字符区间，本件按页码；既有不做跨页文本直拼，本件不做作者/笔记归集 | 分域保留；B 段接线不互引符号 |
| `app/src/main/java/io/legado/app/ui/highlight/HighlightUndoMachine.kt:40` | 删除高亮的撤销 / 重做历史栈：入栈、弹栈、回压、淘汰 | 片段合并裁决，不做历史搬运 | 既有是历史记录栈，无合并段概念；本件不撤销、不入栈 | 互补分域；撤销入口挂接归外层 |
| `app/src/main/java/io/legado/app/ui/highlight/HighlightContrastChecker.kt` | 前景/底色对比度分域校验与自动降档 | 片段归并，与颜色分档无关 | 域不同：既有管可读性配色，本件管页码连续性与文本拼接 | 分域保留，无重叠 |
| `core/src/main/java/io/legado/app/core/compute/ParagraphSegmenter.kt:141` / `LinePageAssembler.kt:407` | 排版层断页策略：标题/诗行不可跨页，正文可断 | 排版切分之后的片段归并 | 上下游关系：既有决定一页内排不排得下、何处断页，本件消费断页后的片段；不重复断页策略 | 分域保留；本件不回写排版规则 |

- 越界登记：未改 `data_scripts/gen-acceptance-cards.py` 与任何 assets；A 线遗留改动未碰；规格切片与原文件只读未改。
