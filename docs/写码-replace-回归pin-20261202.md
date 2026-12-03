# WB235 写码-replace-回归 pin 契约测试

## 交付

只新增 3 个测试件，未新增生产类、未改任何既有文件；沿用既有阈值当前取值，本批不引入新语义（W22）。

| 新测试件（app/src/test/java/io/legado/app/ui/replace/） | @Test | 断言条数 | 被 pin 源码文件 + 行号 |
| --- | --- | --- | --- |
| ReplacePinArbiterContractTest.kt | 11 | 37 | ReplaceRuleArbiter.kt:27,28,29,30-34,36,37,39,41,42,43,44,47-51,77-79,99,100-104,108-109,116-117,129,153-156,164,170,172-173,178-179,184,188-189；ReplaceRuleConflictState.kt:36,50,65-70,93,148-152,163-167 |
| ReplacePinConflictContractTest.kt | 9 | 29 | ReplaceRuleConflictState.kt:22,36,50,75-77,83,93,99,111-114,123-127,136-140,148-152,149,163-167 |
| ReplacePinBatchPlanContractTest.kt | 16 | 38 | ReplaceBatchPlanner.kt:30,31,34,36-39,42,44-47,50,51,52,53-56,59,60,70,74,77,87,91-92,95,96,102-103,105-110,121,125-126,128-129,135-141,143-148,156-160,168-170,176-189,177,184；ReplaceBatchState.kt:37,60,63,66,69,84,94,105,113,118 |

合计 36 个 @Test、104 条断言；每件 ≥6，合计 ≥18（DoD 达标）。

### 各件用途

- **ReplacePinArbiterContractTest**：钉裁决纯函数既有行为——单规则命中回挂、乱序稳定升序、部分相交冲突对优先方与半开重叠段、禁用剔除、空白拒绝、超限截断、成对环标注并剔成员、同规则多段不构成规则间冲突、`order` 入口空白拒绝、提交 / 重置事件迁移、同输入幂等。主路径由既有 `ReplaceRuleArbiterTest` 覆盖，本件不复述。
- **ReplacePinConflictContractTest**：钉模型与密封态字段回挂——`MAX_RULE_COUNT=50` 常量、拒绝态规则可空与空执行序、NoConflict / Conflicted / Ordered / Truncated 四态字段、原因码枚举仅一项、五态同属密封接口。
- **ReplacePinBatchPlanContractTest**：钉批量规划决策表——单条目已规划、确定序排列、空块集 / 负处数 / 重复入块 / 块数超限四拒绝分支、单块超上限拆分守恒、成功推进回滚点、末块完成、首败回起点、有回滚点回退上一点、非可执行态与越界下标原样保留、规划事件分派、重置回空闲、同输入幂等。

### 命名映射（任务书件名 → 落库件名）

新增测试类顶层名统一带 `ReplacePin` 前缀，严禁裸通用名。

| 任务书件名 | 落库文件 / 类名 | 对应既有生产件（只读） |
| --- | --- | --- |
| ReplacePinArbiterContractTest.kt | ReplacePinArbiterContractTest.kt（类同名） | ReplaceRuleArbiter.kt / ReplaceRuleConflictState.kt |
| ReplacePinConflictContractTest.kt | ReplacePinConflictContractTest.kt（类同名） | ReplaceRuleConflictState.kt |
| ReplacePinBatchPlanContractTest.kt | ReplacePinBatchPlanContractTest.kt（类同名） | ReplaceBatchPlanner.kt / ReplaceBatchState.kt |

### W19 查重记录

1. `ls app/src/main/java/io/legado/app/ui/replace`：主件 19 件（含 edit/ 子目录）；`ls app/src/test/java/io/legado/app/ui/replace`：既有顶层测试 8 件 + edit/ 子目录。
2. `grep -rn "ReplacePin\|ReplaceRuleArbiter.*Test\|ReplaceBatchPlanner.*Test" app/src/test`：命中既有 `ReplaceRuleArbiterTest.kt`、`ReplaceBatchPlannerTest.kt` 两件功能单测；落库前目录内无 `ReplacePin*` 件。
3. 等价判定：既有两件为行为单测，不锚源码行号；与本批行号契约 pin 不等价。已覆盖主路径不复述，只补既有件未显式钉的密封态字段回挂、守卫边界、非可执行态 / 越界下标原样保留、枚举穷尽等角。

### W21 阈值口径

阈值均沿用源码既有常量，未自拟数字：`MAX_RULE_COUNT=50`（ReplaceRuleConflictState.kt:93）、`MAX_CHUNK_REPLACEMENTS=50`（ReplaceBatchState.kt:84）、`MAX_CHUNK_COUNT=50`（ReplaceBatchState.kt:94）。源码常量无规格注释处，pin 注释写「沿用既有实现，不新增口径」。任务书提及「优先级 0..100」：三件源码无对应优先级字段或取值区间（`seq` 仅为执行序号，见 ReplaceRuleConflictState.kt:17 KDoc），未据此新增断言口径。

### 未纳入件（并行槽位 / 他域，本单勿碰勿混名）

`ReplaceOrder*`（WB186 新件，归别的层）、`CaptureRef*`、`ReplaceImport*`、`ReplacePreview*`、`ReplaceScope*`、`ReplaceRuleListViewModel`、`ReplaceRuleScreen`、`ReplaceRuleActivity`、`ReplaceRuleModels`、`ReplaceScopeResolver/State`，以及 `edit/` 子目录各件，均不在本单范围。

## 自检

机检末行原文（未改写、未概括）：

- 语法 lint（三新件）：`KOTLIN-LINT: PASS（3 个文件）`
- core 纯净闸（全量）：`✓ core 纯净：955 个 .kt 无平台/androidx 与 ui 反向依赖`
- 顶层查重 `--files`：`TOP-LEVEL-DUP: PASS`
- 顶层查重 `--new-only`：`TOP-LEVEL-DUP: PASS`

行数预算（check-line-budget.py 实测；W20b，单测按覆盖面判，R 为脚本估计值）：

| 文件 | R | 有效行 | 物理行 | 注释密度 | 档位 |
| --- | --- | --- | --- | --- | --- |
| ReplacePinArbiterContractTest.kt | 1 | 133 | 190 | 22% | IN-BAND |
| ReplacePinConflictContractTest.kt | 1 | 106 | 148 | 22% | IN-BAND |
| ReplacePinBatchPlanContractTest.kt | 1 | 156 | 227 | 22% | IN-BAND |

`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`

禁令自检：三新件无 `import android.*` / `androidx.*` / `io.legado.app.ui.book.*`；无 `@Ignore`；无 `assertTrue(true)` 占位；无空体 `@Test`（断言 37/29/38 对测试 11/9/16）；未反射私有成员，仅调用既有公开签名；未新增 API；未改任何既有生产件或既有测试；未跑编译 / 单测；未做任何 git 写操作。

## 未验证项与交接

- 未本地编译、未跑单测（A 段禁本地编译 / 单测，红绿只认云端 CI）；三件行为真值待 B 段 CI 跑过回填。
- 本单未改任何既有生产件或既有测试；工作区其余未跟踪 / 已改动件属并行槽位产物，本棒未触碰。
- 若 B 段 CI 暴露断言与实现不符，以源码既有行为为准修测试，不得反向改生产件迁就测试。
- W22 冲突矩阵：本批三件与既有行为单测入口相同、视角不同（既有件钉行为、本件钉行号契约），无第二套口径、无同义实现并存；如需收口，建议 B 段评估两件是否合并归档，裁决人：B 段或调度层。
