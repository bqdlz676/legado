# WB168 · 高亮批量换色状态机 写码回执

## 交付

新增纯 Kotlin 三件（同包既有件只读未改）：

1. `app/src/main/java/io/legado/app/ui/highlight/HighlightBulkChangeState.kt`（物理 181 行 / 有效 48 行）
   批量换色模型：选中条目、可撤销变更记录、集中阈值、密封三态与两事件、拒绝原因码。
2. `app/src/main/java/io/legado/app/ui/highlight/HighlightBulkRecolor.kt`（物理 165 行 / 有效 96 行）
   纯函数状态机：`apply` 校验落档并生成一条变更记录，`revert` 按记录还原，重复撤销拒绝。
3. `app/src/test/java/io/legado/app/ui/highlight/HighlightBulkRecolorTest.kt`（物理 391 行 / 有效 311 行）
   19 个 `@Test`，覆盖单选 / 多选 / 同色幂等 / 非法档 / 空集 / 重复标识 / 超上限 / 撤销还原 /
   撤销两次拒绝 / 部分原色不同 / 稳定排序 / 确定序 / 恰为上限 / 大样本抽样 / 事件留痕 /
   撤销后再 apply / 空白标识 / 事件入口一致 / 拒绝态透传。

### W21 阈值锚点

- 合法色档键集：只读引用 `HighlightMark.entries` 冻结 `colorToken`，锚
  `app/src/main/java/io/legado/app/ui/highlight/HighlightMark.kt:23-35`；token 色值表
  `docs/落文-设计规格.md:465-469`、`docs/落文-规格切片/切片-03-设计token与四层框架.md:266-273`。
- 条数上限 `MAX_BULK_SIZE = 100`：规格兜底。`docs/落文-规格切片/` 01–27、
  `docs/落文-规格切片/落文-原文-04-八项新功能.md`、`docs/落文-设计规格.md` 均未单列高亮
  批量换色条数上限；沿用同包撤销批量上限先例 `HighlightUndoLimits.MAX_BULK_SIZE = 100`
  （`app/src/main/java/io/legado/app/ui/highlight/HighlightUndoState.kt:23`），整批拒绝、不截断后段。

### 预算（W20b）

职责数 R：公开入口 4（`initial`/`transition`/`apply`/`revert`）+ sealed 分支 3（Empty/Applied/Rejected）
+ 记录不变量 1 = R ≈ 6，标准件档（R 4–7）。主件有效 48 / 96 行，单测有效 311 行，均在标准件区间。

`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`

## 自检

- 语法 lint 末行原文：`KOTLIN-LINT: PASS（3 个文件）`
- core 纯度末行原文：`✓ core 纯净：869 个 .kt 无平台/androidx 与 ui 反向依赖`
- 同包顶层重名闸末行原文：`TOP-LEVEL-DUP: PASS`
- 禁 import 核查：三件均无 `android.*` / `androidx.*` / `io.legado.app.ui.book.*`。

## 未验证项与交接

- 未本地编译、未跑单测（A 段红线）；编译与单测红绿只认云端 CI，待 C/B 段验证。
- 变更序号 `changeSeq` 由调用方序号源注入，本件不分配序号；序号单调与持久化归外层接线。
- 本件只产出批量变更记录，不建第二套撤销栈；撤销栈归同包 `HighlightUndoMachine` /
  `HighlightUndoState`，外层把本件记录接入既有栈即可。

### W22 同义实现冲突矩阵

| 既有件路径 | 既有件口径 | 本件口径 | 差异 | 建议裁决人 |
| --- | --- | --- | --- | --- |
| `app/.../highlight/HighlightUndoMachine.kt` / `HighlightUndoState.kt` | 高亮删除撤销/重做栈：记录入栈、栈深/过期淘汰、撤销弹栈、重做回压 | 本件只产出一条批量换色变更记录，不持有栈、不做入栈淘汰 | 分域：栈生命周期归 Undo 件；本件供记录快照，不另立栈 | B 段接线时核对记录入栈衔接 |
| `app/.../highlight/HighlightMark.kt` | 五档标记枚举：显示名/语义/colorToken/优先级 | 本件色档键只读引用其 `colorToken` 封闭集，不改枚举 | 本件不定义档位；新增档位须同步既有枚举 | 无冲突，沿用既有枚举 |
| `app/.../highlight/HighlightContrastState.kt` / `HighlightContrastChecker.kt` | 底色/前景对比度校验与逐档降档 | 本件只做批量落档与还原，不算对比度、不降档 | 分域：可读性校验归 Contrast 件 | 无冲突 |
| `app/.../association/NodeColorAssigner.kt` / `NodeColorState.kt` | 关联图谱节点按分组循环分配色档 | 本件面向阅读页高亮标记批量换色 | 域不同（图谱节点 vs 高亮标记），键集与复用规则均不同 | 无冲突，仅近义名 |

### 交接事项

- 外层接线需在 apply 成功后把 `HighlightBulkChangeRecord` 交既有撤销栈；revert 后本件回到
  空白态，再次 apply 可生成新记录。
- 若后续规格给出批量换色条数上限条文，回填 `HighlightBulkChangeLimits.MAX_BULK_SIZE` 的 W21 锚点。
