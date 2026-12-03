# 写码-annotate-回归 pin 契约测试（WB203）

## 交付

只新增 3 个测试件，未新增生产类、未改任何既有文件；沿用既有阈值当前取值，本件不引入新语义（W22）。

| 新测试件（core/src/test/java/io/legado/app/core/annotate/） | @Test | 断言条数 | 被 pin 源码文件 + 行号 |
| --- | --- | --- | --- |
| AnchorRelocatorPinContractTest.kt | 9 | 19 | AnchorRelocator.kt:27,30,33,36,60,204-208,212-216,217-224,231-233,234-236,428-435,442-448,473-477 |
| AnnotationVisibilityPinContractTest.kt | 8 | 17 | AnnotationVisibilityFilter.kt:17,49-55,65-68,81-84,83,93-102,123-137,128；AnnotationVisibilityState.kt:33,153 |
| AnnotationListGrouperPinContractTest.kt | 8 | 20 | AnnotationListGrouper.kt:26,49-53,67-77,107-111,127-128,189-192,194-197,203-206；AnnotationListState.kt:40,43,66,69 |

合计 25 个 @Test、56 条断言；每件 ≥6，合计 ≥18（DoD 达标）。

### 各件用途

- **AnchorRelocatorPinContractTest**：钉锚点重定位拒入闸与模糊通道——负旧偏移、上下文取字数非正、候选上限非正三类拒入；上下文长度等值上限放行、片段最短长度等值放行；模糊候选超上限截断、模糊双命中等势并列；候选三级确定序；三项冻结常量。
- **AnnotationVisibilityPinContractTest**：钉可见性过滤矛盾闸与上限口径——章节轴 / 批注员轴同轴双向矛盾；超限态 offending 留空；重复条件去重后再判上限；空白标识条目失败原因；hidden 命中条件只记 Hide 方向；同输入幂等；条件数上限常量。
- **AnnotationListGrouperPinContractTest**：钉列表分组拒绝闸与空组计数——空白标识条目占位回显；章节 / 作者花名册重复项去重计数；条目数等值上限不截断；档位不参与组内定序；非法排序键原因清单；同输入幂等；上限与默认排序键常量。

### W19 查重记录

1. `ls core/src/main/java/io/legado/app/core/annotate`（25 件）与 `core/src/test/java/io/legado/app/core/annotate`（16 件既有测试）。
2. `grep -rn "Pin\|Contract\|Golden" core/src/test`：命中均在其他域 pin/契约件，annotate 包内既有测试无 pin/契约决策表件。
3. 既有 `AnchorRelocatorTest` / `AnnotationVisibilityFilterTest` / `AnnotationListGrouperTest` 为行为单测，主路径覆盖较全，但断言不锚源码行号；本单不与之等价，按任务补决策表 pin 契约件。既有件已覆盖的主路径不重复钉；本批新增钉住的薄弱分支：重定位侧负偏移 / `contextLength≤0` / `maxCandidates≤0`、上下文与片段长度等值边界、模糊截断与模糊并列；可见性侧章节 / 批注员轴矛盾、超限 offending 留空、去重后判上限、命中条件方向约束；分组侧空白标识占位、花名册去重计数、等值上限不截断、档位不定序。
4. 任务书所称「AnnotationVisibilityResolver」在仓内对应公开件为 `AnnotationVisibilityFilter`（annotate 主件无 Resolver 命名件，已 grep 核实）；状态模型为 `AnnotationVisibilityState`，本件按实际公开签名落测试。

### W21 阈值口径

阈值均沿用源码既有常量，未自拟数字：上下文长度 / 上下文上限 / 候选上限见 `AnchorRelocator.kt:27,30,33`；条件数上限见 `AnnotationVisibilityState.kt:33`；条目上限 / 默认排序键见 `AnnotationListState.kt:40,43`。源码常量无规格注释处，pin 注释写「沿用既有实现，不新增口径」。

## 自检

机检末行原文（未改写、未概括）：

- 语法 lint（三新件）：`KOTLIN-LINT: PASS（3 个文件）`
- core 纯净闸（全量）：`✓ core 纯净：919 个 .kt 无平台/androidx 与 ui 反向依赖`
- 顶层查重 `--files`：`TOP-LEVEL-DUP: PASS`
- 顶层查重 `--new-only`：`TOP-LEVEL-DUP: PASS`
- 行数预算：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`

行数预算（check-line-budget.py 实测）：

| 文件 | R | 有效行 | 物理行 | 注释密度 | 档位 |
| --- | --- | --- | --- | --- | --- |
| AnchorRelocatorPinContractTest.kt | 9 | 108 | 173 | 42% | IN-BAND |
| AnnotationVisibilityPinContractTest.kt | 8 | 114 | 173 | 37% | IN-BAND |
| AnnotationListGrouperPinContractTest.kt | 8 | 112 | 170 | 37% | IN-BAND |

禁令自检：三新件无 `import android.*` / `androidx.*` / `io.legado.app.ui.*`；无 `@Ignore`；无 `assertTrue(true)` 占位；无空体 `@Test`；未反射私有成员，仅调用公开签名。

## 未验证项与交接

- 未本地编译、未跑单测（A 段禁本地编译 / 单测，红绿只认云端 CI）；三件行为真值待 B 段 CI 跑过回填。
- 本单未改任何既有生产件或既有测试；工作区其余未跟踪件属并行槽位产物，本棒未触碰。
- 若 B 段 CI 暴露断言与实现不符，以源码既有行为为准修测试，不得反向改生产件迁就测试。
- W22 冲突矩阵：本批三件与既有行为单测语义重叠（同入口不同视角：既有件钉行为、本件钉行号契约），无第二套口径；如需收口，建议 B 段评估两件是否合并归档。
