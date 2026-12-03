# 写码-bubble-回归 pin 契约测试（WB199）

## 交付

只新增 3 个测试件，未新增生产类、未改任何既有文件；沿用既有阈值当前取值，本件不引入新语义（W22）。

| 新测试件（core/src/test/java/io/legado/app/core/bubble/） | @Test | 断言条数 | 被 pin 源码文件 + 行号 |
| --- | --- | --- | --- |
| BubbleTruncatorPinContractTest.kt | 10 | 37 | BubbleTruncationState.kt:26,33,40；BubbleTruncator.kt:38-43,46-51,54-55,64-65,72-73,77,89,105-106,111-115,117-121,127-129,156-159,166 |
| LinkHitPinContractTest.kt | 12 | 28 | LinkHitState.kt:68；LinkHitResolver.kt:34-38,46-49,57-62,64-68,73-78,81-82,83-92,101-105,115-116,119-123 |
| BubbleNestPinContractTest.kt | 11 | 37 | BubbleNestState.kt:20,29,36；BubbleNestPlanner.kt:33-39,42-48,51-57,60-68,77,78-79,83-89,92,94-101,98,106,108-113 |

合计 33 个 @Test、102 条断言；每件 ≥6，合计 ≥18（DoD 达标）。

### 各件用途

- **BubbleTruncatorPinContractTest**：钉截断/展开状态机——完整态、句读边界、硬切、超长拒绝线等值判定、空/空白/不可展开失败分支、重复展开幂等、非展开态收回原样、非正预算兜底、三项冻结常量。
- **LinkHitPinContractTest**：钉点击命中裁决——空清单/区间外无命中、起止含端、类型优先级、同类型取短、三项全并列歧义不替选、目标字典序收口、尺寸不足保留候选、热区阈值等值放行、非法区间优先于空白目标拒绝、同输入幂等。
- **BubbleNestPinContractTest**：钉嵌套层级判定——空集/超行数/单位零/负缩进/跳层五档拒绝、逐级分层与缩进量换算、向下取整、超上限夹取留痕、上限等值放行、行序确定、三项冻结常量。

### W19 查重记录

1. `ls core/src/main/.../core/bubble` 与 `core/src/test/.../core/bubble`：主件 24 件、既有测试 16 件。
2. `grep -rn "Pin\|Contract\|Golden" core/src/test`：命中 0 处，既有测试无 pin/契约决策表件。
3. 既有 `BubbleTruncatorTest` / `LinkHitResolverTest` / `BubbleNestPlannerTest` 为行为单测，分支覆盖较全，但断言不锚源码行号；本单不与之等价，按任务补决策表 pin 契约件。既有件已覆盖的主路径在 pin 件中只做行号锚定复述；新增钉住的薄弱分支：截断器拒绝线等值与 `rejectAbove ≤ 0` 兜底、`collapse` 非展开态原样返回；命中裁决非法区间与空白目标混存的分档优先级、热区 44 等值边界；嵌套上限等值放行。

### W21 阈值口径

三项阈值均沿用源码既有常量，未自拟数字：行数/字数/超长拒绝线见 `BubbleTruncationBudget`（State.kt:26,33,40）；最小可点边长见 `LinkHitBudget.MIN_TAP_UNITS`（State.kt:21）；缩进单位/层级上限/行数上限见 `NestBudget`（State.kt:20,29,36）。源码常量无规格注释处，pin 注释写「沿用既有实现，不新增口径」。

## 自检

机检末行原文（未改写、未概括）：

- 语法 lint（三新件）：`KOTLIN-LINT: PASS（3 个文件）`
- core 纯净闸（全量）：`✓ core 纯净：907 个 .kt 无平台/androidx 与 ui 反向依赖`
- 顶层查重 `--files`：`TOP-LEVEL-DUP: PASS`
- 顶层查重 `--new-only`：`TOP-LEVEL-DUP: PASS`
- 行数预算：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`

行数预算（check-line-budget.py 实测）：

| 文件 | R | 有效行 | 物理行 | 注释密度 | 档位 |
| --- | --- | --- | --- | --- | --- |
| BubbleTruncatorPinContractTest.kt | 10 | 131 | 206 | 36% | IN-BAND |
| LinkHitPinContractTest.kt | 12 | 184 | 259 | 25% | IN-BAND |
| BubbleNestPinContractTest.kt | 11 | 99 | 169 | 47% | IN-BAND |

禁令自检：三新件无 `import android.*` / `androidx.*` / `io.legado.app.ui.*`；无 `@Ignore`；无 `assertTrue(true)` 占位；无空体 `@Test`；未反射私有成员，仅调用公开签名。

## 未验证项与交接

- 未本地编译、未跑单测（A 段禁本地编译/单测，红绿只认云端 CI）；三件行为真值待 B 段 CI 跑过回填。
- 本单未改任何既有生产件或既有测试；工作区其余未跟踪件属并行槽位产物，本棒未触碰。
- 若 B 段 CI 暴露断言与实现不符，以源码既有行为为准修测试，不得反向改生产件迁就测试。
- W22 冲突矩阵：本批三件与既有行为单测语义重叠（同入口不同视角：既有件钉行为、本件钉行号契约），无第二套口径；如需收口，建议 B 段评估两件是否合并归档。
