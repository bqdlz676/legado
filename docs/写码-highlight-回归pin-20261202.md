# 写码-highlight-回归 pin 契约测试（WB209）

## 交付

只新增 3 个测试件，未新增生产类、未改任何既有文件；沿用既有阈值当前取值，本批不引入新语义（W22）。

| 新测试件（app/src/test/java/io/legado/app/ui/highlight/） | @Test | 断言条数 | 被 pin 源码文件 + 行号 |
| --- | --- | --- | --- |
| HighlightPinMarkContractTest.kt | 10 | 41 | HighlightMark.kt:23,26,29,32,35,38,41,45,48-49 |
| HighlightPinUndoContractTest.kt | 11 | 23 | HighlightUndoState.kt:17,23,29,45-52,65,69,72,79,82,85,88,91,108,114,117,125,128,136,150,153,156 |
| HighlightPinSpanContractTest.kt | 9 | 18 | HighlightSpanResolver.kt:32,35,38,41,44,47,50,53,60,63,73,83,86,99,107,109,154,174-179,196-200,208,214 |

合计 30 个 @Test、82 条断言；每件 ≥6，合计 ≥18（DoD 达标）。

### 各件用途

- **HighlightPinMarkContractTest**：钉五档标记现状决策表——逐档展示名 / 语义 / 色 token 名 / 优先级 tuple，优先级降序链 5→1，token 反查全五档与未命中 null，互斥标志恒真。
- **HighlightPinUndoContractTest**：钉撤销状态件三处阈值常量现状（20 / 100 / 300_000L）、条目六字段快照、记录条数与书籍去重集合、五条拒绝原因序位、密封状态四分支与密封事件三变体穷尽。
- **HighlightPinSpanContractTest**：钉单条上限 500 现状、恰达上限放行、上界等于正文长放行、负长度跳过上界校验、八条拒绝原因序位、裁决密封五分支穷尽，以及撤销路径既有件漏测的畸形既有区间 / 倒置选区两分支与同输入确定性。

### 命名映射（任务书件名 → 落库件名）

事故后硬规矩：新增测试类顶层名必须带本单主题前缀 `HighlightPin`，严禁裸通用名。

| 任务书件名 | 落库文件 / 类名 |
| --- | --- |
| HighlightMarkPinContractTest.kt | HighlightPinMarkContractTest.kt（类 HighlightPinMarkContractTest） |
| HighlightUndoPinContractTest.kt | HighlightPinUndoContractTest.kt（类 HighlightPinUndoContractTest） |
| HighlightSpanPinContractTest.kt | HighlightPinSpanContractTest.kt（类 HighlightPinSpanContractTest） |

### W19 查重记录

1. `ls app/src/main/java/io/legado/app/ui/highlight`：主件 25 件；`ls app/src/test/java/io/legado/app/ui/highlight`：既有测试 12 件 + edit 子目录。
2. `grep -rn "Pin\|Contract\|Golden" app/src/test`：`ui/highlight` 目录内落库前仅 `HighlightRuleUiContractTest.kt` 一件 Contract 命名，无 `HighlightPin*` 件。
3. 等价判定：既有 `HighlightSpanResolverTest`（19 @Test）覆盖裁决五主路径与多数边界，`HighlightUndoMachineTest`（17 @Test）覆盖机器迁移编排；两件为行为单测，不锚源码行号。本批不与之等价：既有件钉行为、本件钉行号契约。缺失分支才补：五档 tuple 现状表、阈值常量现值、枚举 / 密封分支构成、撤销路径畸形与倒置两分支、恰达上限与等长边界。已覆盖主路径不复述。

### W21 阈值口径

阈值均沿用源码既有常量，未自拟数字：`MAX_UNDO_DEPTH=20`（HighlightUndoState.kt:17）、`MAX_BULK_SIZE=100`（:23）、`UNDO_TTL_MILLIS=300_000L`（:29）、`MAX_SELECTION_LENGTH=500`（HighlightSpanResolver.kt:99）。源码常量无规格注释处，pin 注释写「沿用既有实现，不新增口径」。

### 未纳入件（并行槽位 / 他域，本单勿碰勿混名）

CrossPageHighlight*、HighlightBulkChangeState / HighlightBulkRecolor、HighlightContrast*、HighlightGroupManageDialog、HighlightHit*、HighlightRule*、HighlightStats*、HighlightTagBind*、SelectionHandle*，以及本批并行槽位新增 HighlightPriorityState / HighlightPriorityResolver，均不在本单范围。

## 自检

机检末行原文（未改写、未概括）：

- 语法 lint（三新件）：`KOTLIN-LINT: PASS（3 个文件）`
- core 纯净闸（全量）：`✓ core 纯净：928 个 .kt 无平台/androidx 与 ui 反向依赖`
- 顶层查重 `--files`：`TOP-LEVEL-DUP: PASS`
- 顶层查重 `--new-only`：`TOP-LEVEL-DUP: PASS`

行数预算（check-line-budget.py 实测；W20b，单测按覆盖面判，R 为脚本估计值）：

| 文件 | R | 有效行 | 物理行 | 注释密度 | 档位 |
| --- | --- | --- | --- | --- | --- |
| HighlightPinMarkContractTest.kt | 1 | 92 | 136 | 29% | IN-BAND |
| HighlightPinUndoContractTest.kt | 1 | 126 | 180 | 24% | IN-BAND |
| HighlightPinSpanContractTest.kt | 1 | 119 | 183 | 28% | IN-BAND |

`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`

禁令自检：三新件无 `import android.*` / `androidx.*` / `io.legado.app.ui.book.*`；无 `@Ignore`；无 `assertTrue(true)` 占位；无空体 `@Test`；未反射私有成员，仅调用既有公开签名；未新增 API；未改任何既有生产件或既有测试。

## 未验证项与交接

- 未本地编译、未跑单测（A 段禁本地编译 / 单测，红绿只认云端 CI）；三件行为真值待 B 段 CI 跑过回填。
- 本单未改任何既有生产件或既有测试；工作区其余未跟踪 / 已改动件属并行槽位产物，本棒未触碰。
- 若 B 段 CI 暴露断言与实现不符，以源码既有行为为准修测试，不得反向改生产件迁就测试。
- W22 冲突矩阵：本批三件与既有行为单测入口相同、视角不同（既有件钉行为、本件钉行号契约），无第二套口径、无同义实现并存；如需收口，建议 B 段评估两件是否合并归档，裁决人：B 段或调度层。
