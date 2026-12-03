# 写码-association-回归pin-20261202

## 交付

结论：只新增 3 件 AssocPin 前缀回归 pin 测试，未新增生产类、未改任何既有文件；既有三件等价测试已覆盖主路径，本批只 pin 其未钉的缺口分支（W19）。

### 被 pin 文件 + 行号 + 断言条数

| 被 pin 生产文件（行号锚点） | 新测试件 | @Test | 断言条数 |
| --- | --- | --- | --- |
| `app/src/main/java/io/legado/app/ui/association/EdgeLabelState.kt`（:50 FULL_MAX_EDGES=12、:57 SPARSE_MAX_EDGES=40、:64 NODE_FULL_MAX=24、:71 DENSITY_CAP=12、:84-87 默认预算回源）；`EdgeLabelDensityResolver.kt`（:39 档位未知闸、:47 边数负闸、:55 节点数负闸、:63 上限非正闸、:71 无边短路、:76 档位关闭、:81 全显双侧 ≤、:86 超抽稀上限、:91-98 抽稀守恒） | `app/src/test/java/io/legado/app/ui/association/AssocPinEdgeLabelContractTest.kt` | 8 | 16 |
| `app/src/main/java/io/legado/app/ui/association/RelationLayoutStepper.kt`（:32-38 配置回源、:82 超量 > 上限、:87 节点权重有限性、:96 边权重有限性、:105 边界有限性、:149 既有坐标有限性、:319 拒绝文案留痕、:371 代数 +1、:387 非迭代中态丢步、:425 非迭代态代数起算 0）；`RelationLayoutState.kt`（:110 MAX_NODES=60、:117 MAX_STEPS=300、:120 CONVERGENCE_EPS=0.5、:123 DAMPING=0.85） | `app/src/test/java/io/legado/app/ui/association/AssocPinLayoutStepperContractTest.kt` | 10 | 22 |
| `app/src/main/java/io/legado/app/ui/association/NodeLabelPlacer.kt`（:38 配置非法闸、:48 坐标有限性、:54 宽高非正、:67-71 重复 id 文案、:84 关阀后续隐藏、:96 达预算关阀、:106 全撞隐藏、:109 落位入账、:123 降级原因归并）；`NodeLabelLayoutState.kt`（:82-89 方位固定次序、:137 DEFAULT_GAP_PX=6.0、:143 DEFAULT_MAX_OCCLUSIONS=200、:153-154 默认配置回源） | `app/src/test/java/io/legado/app/ui/association/AssocPinNodeLabelContractTest.kt` | 8 | 14 |

合计 @Test 26（≥18），断言 52；三件各 ≥6 @Test。

### 命名映射 / 未纳入件

- 任务书「EdgeLabelPlanner」按 `ls` 核准实际为 `EdgeLabelState.kt` + `EdgeLabelDensityResolver.kt`（包内无 Planner 类），pin 件命名 `AssocPinEdgeLabelContractTest.kt`。
- 任务书「RelationLayoutStepper 相关件」实际为 `RelationLayoutStepper.kt` + `RelationLayoutState.kt`，pin 件 `AssocPinLayoutStepperContractTest.kt`。
- 任务书「NodeLabelPlacer 相关件」实际为 `NodeLabelPlacer.kt` + `NodeLabelLayoutState.kt`，pin 件 `AssocPinNodeLabelContractTest.kt`。
- 既有等价测试（禁改，仅对照覆盖度）：`EdgeLabelDensityResolverTest.kt`、`RelationLayoutStepperTest.kt`、`NodeLabelPlacerTest.kt`；主路径与多数拒绝分支已由其覆盖，本批不重复钉。
- 并行槽位新件（勿碰、勿混名）：`AssociationFilterState/Planner`、`AssociationOverlapState/Resolver` 及其测试，本批未读未改。
- 常量口径：MAX_NODES=60、MAX_STEPS=300、DENSITY_CAP=12 等均沿用既有实现现状，不新增口径；规格无条目处沿用既有 KDoc 兜底理由，本批不自拟数值。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py <三件>`：三件末行均为 `KOTLIN-LINT: PASS（1 个文件）`。
- 顶层查重 `--files` 末行：`TOP-LEVEL-DUP: PASS`。
- 顶层查重 `--new-only` 末行：`TOP-LEVEL-DUP: PASS`。
- 行数预算末行：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`。
- core 纯度末行：`✓ core 纯净：931 个 .kt 无平台/androidx 与 ui 反向依赖`。
- R / LINE-BUDGET：脚本估 R=1（测试件）；有效行 90 / 107 / 92，物理行 134 / 163 / 133，注释密度 24% / 22% / 23%，均 IN-BAND。
- 禁项扫描：无 `import android.*` / `androidx.*` / `io.legado.app.ui.book.*`；无 `@Ignore`、无 `assertTrue(true)`、无空 `@Test`。

## 未验证项与交接

- 未本地编译、未跑单测（A 段禁编译禁跑，红绿只认云端 CI）；断言真值待 C/B 段验证。
- 未钉分支：`RelationLayoutStepper.kt:400` 步数上限 MAX_STEPS=300 用尽落 `Failed` 一支，需驱动 300 步且不收敛，本批未构造夹具；`NON_FINITE_RESULT`（事后坐标非有限）在有限输入下不可达，未强行触发。
- `EdgeLabelDensityResolver` 抽稀算术与守恒主路径、`NodeLabelPlacer` 六方位落位与打乱确定性，已由既有测试覆盖，本批不重复。
- 交接：若 B 段补步数上限夹具，建议另立单接 `RelationLayoutReducer.onStep` 的 `steps >= MAX_STEPS` 出口；本批未改 reducer 生产件。
