# 写码-render-回归pin-20261202（WB198）

## 交付

只新增 3 个测试件，未新增生产类、未改任何既有文件；断言只调用既有公开签名，不引入新 API（W22：本件不引入新语义，只做既有行为的回归钉住）。

| 被 pin 的生产文件 | 钉住的决策表行号 | 新测试件 | @Test 条数 | 物理行 / 有效行 |
| --- | --- | --- | --- | --- |
| core/src/main/java/io/legado/app/core/render/PageHeaderPlanner.kt:66,79-90,96,107-116,166-177,180-186,284-290；PageHeaderState.kt:34,46,49 | 字段上限边界、空段布局、固定段序、事件首条、页码恰宽不溢出、半角格宽、幂等 | core/src/test/java/io/legado/app/core/render/PageHeaderPlannerPinTest.kt（类 RenderPinPageHeaderPlannerTest） | 7 | 124 / 85 |
| core/src/main/java/io/legado/app/core/render/DropCapPlanner.kt:20-23,54-58,97-105,133-140,157,162,167-176,191-199,207,209,213-215；DropCapState.kt:34 | 零缩进边界、数字首字分类、半角标点回退、跳空事件、回退缩进跟随规格、闭引号回退、跳空对齐 | core/src/test/java/io/legado/app/core/render/DropCapPlannerPinTest.kt（类 RenderPinDropCapPlannerTest） | 7 | 111 / 74 |
| core/src/main/java/io/legado/app/core/render/TableLayoutPlanner.kt:21-22,112-121,122,148-150,151-160,170-171,175-183,257-261；TableLayoutState.kt:32,41,44 | 空单元格清单兜底、自然总宽恰等边界、零宽列、负宽列序、校验通过事件、列内单元格序、幂等 | core/src/test/java/io/legado/app/core/render/TableLayoutPlannerPinTest.kt（类 RenderPinTableLayoutPlannerTest） | 7 | 127 / 84 |

合计 @Test 21（每件 7，≥6；三件合计 ≥18）。R 估值（公开入口 + sealed 分支 + 关键不变量，按被钉生产件数）：PageHeaderPlanner R≈12、DropCapPlanner R≈13、TableLayoutPlanner R≈11；单测按覆盖面判，有效行 74–85，均在标准件单测区间内。

### W19 撞车三查结论

- ① 目录列举：`core/src/main/java/io/legado/app/core/render/` 与 `core/src/test/java/io/legado/app/core/render/` 均已列举；三件目标各有既有测试件：PageHeaderPlannerTest.kt、DropCapPlannerTest.kt、TableLayoutPlannerTest.kt。
- ② 近义名查重：`grep -rn "Pin\|Regression\|Golden\|Snapshot" core/src/test` 命中件均为其他域既有件，render 包内无既有 Pin/Regression/Snapshot 命名件。
- ③ 覆盖比对：既有三件已覆盖主路径、四态/三态拒绝与幂等；本批只补既有测试未显式钉住的边界值、空段/兜底布局、事件节点与格宽口径（见上表行号），不重复钉已覆盖分支。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py <3 个新件>` 末行原文：`KOTLIN-LINT: PASS（3 个文件）`
- `python3 data_scripts/check-core-purity.py` 末行原文：`✓ core 纯净：907 个 .kt 无平台/androidx 与 ui 反向依赖`
- `python3 data_scripts/check-top-level-dup.py --files <3 个新件>` 末行原文：`TOP-LEVEL-DUP: PASS`；`--new-only` 末行原文：`TOP-LEVEL-DUP: PASS`
- `python3 data_scripts/check-line-budget.py <3 个新件>` 末行原文：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`
- 禁项复查：三件无 `import android.*` / `androidx.*` / `io.legado.app.ui.*`；无 `@Ignore`；无 `assertTrue(true)` 占位；断言均可失败。

## 未验证项与交接

1. 禁本地编译：三件未跑 gradle/单测，红绿只认云端 CI；本批为纯测试件，未触碰生产件。
2. TablePageState.kt 归属 TablePageSplitter（跨件只读对照）：其决策表（单页/分页/七类拒绝）已由既有 TablePageSplitterTest.kt 23 条覆盖，本批未重复钉；若后续需补跨页边界 pin，另立单。
3. 既有件未改动：git status 中本批仅 3 个未跟踪新测试件；既有 PageHeaderPlannerTest / DropCapPlannerTest / TableLayoutPlannerTest / TablePageSplitterTest 零改动。
4. 口径沿用：阈值（2.0 格 / 24 字 / 占行 2..3 / 最小列宽 2 / 列数上限 20 / 行数 200 / 页数 12 等）均沿用既有实现取值，未新增锚点与口径；源码常量无注释说明处，测试注释已标「沿用既有实现，不新增口径」。
5. W22 冲突矩阵：本批无同名/同义第二套实现；render 包内三件规划器职责互斥（页眉三段 / 首字下沉 / 列宽分配），与 TablePageSplitter（跨页断行）无口径重叠。
