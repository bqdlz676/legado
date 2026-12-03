# 写码-association-回归pin2-20261202（WB234）

## 交付

只新增 3 个测试件，未新增生产类、未改任何既有文件；沿用既有阈值当前取值，不引入新语义（W22）。
新件顶层名一律带 `AssocPin2` 前缀，与 WB215 的 `AssocPinEdgeLabel/AssocPinLayoutStepper/AssocPinNodeLabel` 系列区分。

### 被 pin 文件 + 行号 + 断言条数

| 新测试件（app/src/test/java/io/legado/app/ui/association/） | @Test | 断言条数 | 被 pin 源码文件 + 行号 |
| --- | --- | --- | --- |
| AssocPin2DensityContractTest.kt | 8 | 17 | `EdgeLabelDensityResolver.kt`：:39 档位未知闸、:47 边数负闸、:55 节点数负闸、:63 上限非正闸、:76 档位关闭、:81 全显双侧 ≤、:86 超抽稀上限、:91 间隔、:92 显示数、:93 隐藏数守恒；`EdgeLabelState.kt`：:50 FULL_MAX_EDGES=12、:57 SPARSE_MAX_EDGES=40、:64 NODE_FULL_MAX=24、:71 DENSITY_CAP=12 |
| AssocPin2FilterContractTest.kt | 8 | 12 | `AssociationFilterPlanner.kt`：:37 空节点集闸、:46 节点数超限闸、:56 类型空白闸、:65 trim 归一、:66 类型去重、:70 类型数超限闸、:80 勾选 trim、:82 勾选空白闸、:92 未知键闸、:102-105 字典序、:106 隐藏计数、:131-132 归约透传；`AssociationFilterState.kt`：:55 MAX_NODE_COUNT=30、:65 MAX_TYPE_COUNT=8 |
| AssocPin2OverlapContractTest.kt | 10 | 21 | `AssociationOverlapResolver.kt`：:34-42 配置非法闸、:35 上限零值、:52-59 键重复闸、:63-69 半径闸、:70-76 坐标闸、:80-86 超上限载荷、:89-102 悬空边闸、:103 线宽闸、:113 稳定序、:160-161 NoOverlap 回带；`AssociationOverlapState.kt`：:110 MAX_NODES=60、:117 MAX_ITERATIONS=300、:124 节点留白 4.0、:130 连线留白 2.0、:142-151 默认配置回源 |

合计 26 个 @Test、50 条断言；每件 ≥6，合计 ≥18（DoD 达标）。

### 各件用途

- **AssocPin2DensityContractTest**：钉密度求解器剩余决策表角——边数负先于上限非正、档位未知先于节点数负、奇数边数抽稀算术精确值（13→间隔 2 / 显 7 / 藏 6）、节点等值边界叠加边数超全显上限、拒绝详情带回上限值、零档关闭隐藏、双等值边界全显、拒绝态幂等。
- **AssocPin2FilterContractTest**：钉过滤归约闸门次序（空集→超节点数→类型空白→类型超限；勾选空白→未知键）、类型键与勾选键 trim 归一、勾选快照字典序回带、归约已计算分支不挂旧快照、同类型重复节点不占类型上限。
- **AssocPin2OverlapContractTest**：钉重排求解器闸门次序（配置→键重复→半径→坐标；悬空边→线宽）、默认配置回源常量、超硬上限回带实际条数、半径 / 线宽 NaN 拒绝、maxNodes / maxIterations 零值拒绝、无重叠输出字典序稳定。

### W19 查重记录

1. `ls app/src/main/java/io/legado/app/ui/association`（62 件）与 `app/src/test/java/io/legado/app/ui/association`（28 件既有测试；落码后目录 31 件）。
2. `grep -rn "AssocPin2\|EdgeLabelDensity\|AssociationFilter\|AssociationOverlap" app/src/test app/src/main`：既有行为单测 `EdgeLabelDensityResolverTest.kt` / `AssociationFilterPlannerTest.kt` / `AssociationOverlapResolverTest.kt` 与 WB215 `AssocPinEdgeLabelContractTest.kt` 命中；无任何 `AssocPin2` 同名件。
3. 读疑似件正文判语义等价：三件既有行为单测主路径与多数拒绝分支已覆盖；WB215 Pin 已钉密度默认预算回源、节点等值、部分闸门序、档位关闭优先、无边短路。本批不与之等价重复，只补未钉角；既有已覆盖主路径不重复钉。

### 与 WB215 的边界 / 未纳入件

- **分工边界**：WB215 钉 `EdgeLabelDensityResolver` 缺口 + `RelationLayoutStepper` + `NodeLabelPlacer` 三组；本单只做 Density 剩余角、`AssociationFilterPlanner`、`AssociationOverlapResolver` 三组，入口与状态件均不交叉。
- **Density 重叠说明**：WB215 `AssocPinEdgeLabelContractTest.kt` 已钉默认预算、节点等值全显、节点超一降级、档位未知>边数负、边数负>节点数负、节点数负>上限非正、档位关闭优先超上限、无边短路；本件不重复，仅补剩余闸门对与算术 / 等值 / 详情 / 幂等角。
- **未纳入（并行槽位 / 别域，勿碰）**：`RelationLayoutStepper` 主路径、`NodeLabelPlacer`、`GraphZoomResolver`、`NodeColorAssigner`、`GroupFoldMachine`、`FacetSearchReducer`、`RelationTimelineMachine` 等本批未读未改；不回测 WB215 三件。
- **口径重叠（W22）**：本批与既有行为单测同入口、不同视角（既有钉行为、本件钉行号契约），无第二套口径、无同义双实现并存。

### W21 阈值口径

节点 60 / 迭代 300 / 节点留白 4.0 / 连线留白 2.0（`AssociationOverlapState.kt:110,117,124,130`）、密度上限 12（`EdgeLabelState.kt:71`）、过滤节点 30 / 类型 8（`AssociationFilterState.kt:55,65`）均沿用源码既有常量；源码常量无规格注释处，pin 注释写「沿用既有实现，不新增口径」，本批不自拟数字。

## 自检

机检末行原文（未改写、未概括）：

- 语法 lint（三新件）：`KOTLIN-LINT: PASS（3 个文件）`
- core 纯净闸（全量）：`✓ core 纯净：955 个 .kt 无平台/androidx 与 ui 反向依赖`
- 顶层查重 `--files`：`TOP-LEVEL-DUP: PASS`
- 顶层查重 `--new-only`：`TOP-LEVEL-DUP: PASS`
- 行数预算：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`

行数预算（check-line-budget.py 实测，W20b）：

| 文件 | R | 有效行 | 物理行 | 注释密度 | 溢出比 | 档位 |
| --- | --- | --- | --- | --- | --- | --- |
| AssocPin2DensityContractTest.kt | 1 | 103 | 151 | 25% | 0.25× | IN-BAND |
| AssocPin2FilterContractTest.kt | 1 | 94 | 145 | 23% | 0.22× | IN-BAND |
| AssocPin2OverlapContractTest.kt | 1 | 96 | 156 | 26% | 0.23× | IN-BAND |

禁令自检：三新件无 `import android.*` / `androidx.*` / `io.legado.app.ui.book.*`；无 `@Ignore`；无 `assertTrue(true)` 占位；无空体 `@Test`；未反射私有成员，仅调用公开签名；未跑编译 / 单测。`git status` 中 tracked 改动仅 `data_scripts/gen-acceptance-cards.py`（并行槽位既有改动，本棒未触碰）；本棒产出仅上述三个未跟踪新件。

## 未验证项与交接

- 未本地编译、未跑单测（A 段禁本地编译 / 单测，红绿只认云端 CI）；三件断言真值待 C/B 段 CI 跑过回填。
- 本单未改任何既有生产件或既有测试；工作区其余未跟踪件属并行槽位产物，本棒未触碰。
- 未钉角：`AssociationOverlapResolver` 节点-连线残余对在超迭代清单中的 `edgeId` 载荷需构造压线且一轮不收敛夹具，本批未强行触发；`AssociationFilterPlanner.reduce` 拒绝态挂旧快照已由既有单测覆盖，本批不重复。
- 若 B 段 CI 暴露断言与实现不符，以源码既有行为为准修测试，不得反向改生产件迁就测试。
- R / LINE-BUDGET：R=1（测试件）；LINE-BUDGET 末行 `LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`。
