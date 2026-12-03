# WB103 高亮删除撤销 / 重做栈状态机 · 写码回执（2026-12-02）

## 交付

新增三件纯 Kotlin（只做模型与纯函数裁决；无 android/androidx/ui 反向 import）：

1. `app/src/main/java/io/legado/app/ui/highlight/HighlightUndoState.kt`
   物理 157 / 有效 45 行。删除条目模型（高亮 id、所属书 id、章节标识、区块起止、删除时刻）、可撤销记录（批量合并单元）、拒绝原因枚举（5 类）、四态 sealed（可撤销 / 已撤销无重做 / 无可撤销 / 拒绝）与三事件 sealed（删除 / 撤销 / 重做）；阈值集中在 `HighlightUndoLimits`。
2. `app/src/main/java/io/legado/app/ui/highlight/HighlightUndoMachine.kt`
   物理 216 / 有效 133 行。纯函数状态机：批量删除合并为一条记录入栈；入栈先按存活时长淘汰过期记录、再按栈深淘汰最旧记录，两类淘汰条数经 `UndoMachineResult` 显式回报；撤销弹栈到重做栈、重做回压撤销栈；任何新删除清空重做栈；空条目 / 栈深非正 / 批量超上限分别拒绝；同输入幂等、结果确定、不依赖 hash 序。
3. `app/src/test/java/io/legado/app/ui/highlight/HighlightUndoMachineTest.kt`
   物理 425 / 有效 345 行，19 个 `@Test`。

### 预算（W20b）

- R 值：`HighlightUndoMachine.kt` R=5（公开入口 5：initial / transition / delete / undo / redo；私有不变量 2：既有栈提取、条目校验），标准件档；`HighlightUndoState.kt` R=7（sealed 状态 4 分支 + sealed 事件 3 分支）。
- 实测：主件有效 133 行（标准件 300–520 下限以下——职责收敛为栈搬运与淘汰裁决，无可再拆模块，不压注释凑行）；单测有效 345 行（200–420 档内）；合计有效 523，未触硬顶 900。三件 `check-line-budget.py` 均判 IN-BAND，溢出比 0.09× / 0.26× / 0.82×，≤1.10 免申辩。

### 常量锚点（W21）

- `MAX_UNDO_DEPTH = 20`：兜底。`docs/落文-规格切片/落文-原文-04-八项新功能.md` 与各切片均未单列高亮删除撤销栈深上限（grep「撤销 / 重做 / 回滚」仅命中画板域 `docs/落文-规格切片/切片-12-画板InkSlate.md:9,11`，与本域无关）；取值理由：覆盖最近一次到最近二十次删除动作，超出淘汰最旧并回报条数，参考同包先例 `app/src/main/java/io/legado/app/ui/highlight/HighlightRuleTransferMachine.kt:25`（`MAX_ENTRIES = 200`）的上限集中口径。
- `MAX_BULK_SIZE = 100`：兜底。规格无条目；取值理由：一次多选删除的常见量级低于规则贴入，在先例 200 上下调至 100，超出整批拒绝、不截断后段。
- `UNDO_TTL_MILLIS = 300_000L`（5 分钟）：兜底。规格无条目；取值理由：避免跨会话残留过期删除记录，早于 `now - TTL` 的记录下次入栈时淘汰并回报条数。

## 自检

机检命令与末行原文：

- `python3 data_scripts/kotlin-syntax-lint.py <每个新增 .kt>`（三件一次传入，rc=0）：
  - `KOTLIN-LINT: PASS（3 个文件）`
- `python3 data_scripts/check-core-purity.py`（无参全量）：
  - `✓ core 纯净：770 个 .kt 无平台/androidx 与 ui 反向依赖`
- `python3 data_scripts/check-line-budget.py <三个新文件>`：
  - `HighlightUndoState.kt  standard R=7  有效=45  物理=157  注释密度=193% 溢出=0.09×  IN-BAND`
  - `HighlightUndoMachine.kt  standard R=5  有效=133  物理=216  注释密度=47%  溢出=0.26×  IN-BAND`
  - `HighlightUndoMachineTest.kt  test     R=1  有效=345 物理=425  注释密度=5%   溢出=0.82×  IN-BAND`
  - `LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`

禁项复核：三件无 `import android.*` / `androidx.*` / `io.legado.app.ui.*`（测试仅引 `org.junit.*`）；无 `@Ignore`；未删既有测试；未改同包既有文件（WB15/22/32/48/72/92 件只读未碰）；未跑编译 / 单测 / git 写命令。

## 未验证项与交接

- 未本地编译、单测未执行（禁本地编译红线）；编译与单测红绿只认云端 CI，本单不声称通过。
- 本单只做历史栈裁决：数据库真正删除、落库写入、撤销后的区间回填与 UI 提示均留待外层接线；时刻由调用方时钟注入，机器自身不读时钟。
- W22 同义实现冲突矩阵：

| 既有件 | 既有口径 | 本件口径 | 逐项差异 | 建议裁决 |
| --- | --- | --- | --- | --- |
| `app/src/main/java/io/legado/app/ui/highlight/HighlightSpanResolver.kt:143`（`resolveUndo`） | 单次裁决：选区命中既有区间即移除，返回命中区间清单；空栈 / 未命中 / 选区非法拒绝 | 删除动作的撤销 / 重做历史栈：记录入栈、弹栈、回压、淘汰与过期；批量合并为一条 | 既有是「选区→命中区间」的当场裁决，无栈、无重做、无批量合并、无过期；本件不做命中判定，只搬运历史记录。两层互补不冲突 | B 段接线：撤销入口先查本件栈，选区命中裁决仍归 resolver；是否在 resolver 旁挂本件由调度层裁决 |
| `app/src/main/java/io/legado/app/ui/replace/ReplaceBatchPlanner.kt:4`（回滚点链） | 批量替换执行编排：块成功推进回滚点、块失败回退上一点，回滚点记累计处数 | 用户侧删除高亮的撤销 / 重做历史，保留被删条目快照，整条可回退 | 域不同：既有是替换进度编排，不保留被删条目内容；本件不碰替换切块。回滚点 ≠ 撤销栈 | 分域保留，不合并；B 段若需替换动作撤销另立单 |
| `core/src/main/java/io/legado/app/core/annotate/AnnotationMerger.kt:1`（相邻批注合并） | 同章相邻 / 重叠批注区间折成合并段，跨章各自成段 | 高亮删除历史记录，不做区间归并 | 域不同：既有是合并分域，本件是删除历史；条目归属书 id 在记录内原样保留，机器不跨书归并 / 拆分 | 分域保留；跨书展示分组归外层分组器 |

- 越界登记：未改 `data_scripts/gen-acceptance-cards.py` 与任何 assets；A 线遗留改动未碰；规格切片与原文件只读未改。
