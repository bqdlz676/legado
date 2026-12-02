# WB62 高亮选区手柄调整状态机 · 写码回执（2026-12-02）

## 交付

新增三件纯 Kotlin（未碰既有文件，无 android/androidx/ui 反向 import）：

1. `app/src/main/java/io/legado/app/ui/highlight/SelectionHandleState.kt`
   物理 156 / 有效 64 行。选区模型 `SelectionRange`（起、止、文本长度）、手柄枚举
   `SelectionHandle`（起点柄 / 终点柄）、钳回归类 `ClampKind`、拒绝原因
   `HandleRejectReason`、事件 `HandleEvent`（按下 / 移动 / 抬手）与 sealed 状态
   `HandleState`：`Idle` 静止（携带起止）/ `Dragging` 拖动中（携带移动手柄与新位置）/
   `Swapped` 已交换（携带交换后起止与触发手柄）/ `ClampedBack` 触边界钳回（携带钳后位置、
   原始请求位置与钳回归类）/ `Rejected` 拒绝（原因：负位置 / 越界 / 零长度选区）。
2. `app/src/main/java/io/legado/app/ui/highlight/SelectionHandleMachine.kt`
   物理 251 / 有效 177 行。纯函数状态机：拖起点柄越过终点自动交换并标 `Swapped`；拖到文本
   首 / 尾边界钳回并标 `ClampedBack`；最小长度 1 码元，拖动导致长度 0 时钳回防空选区；
   位置负值或超文本长度拒绝且不改写既有区间；抬手回 `Idle`；同位置拖动幂等；连续拖动按当前
   区间累积；事件序稳定。公开入口：`idle` / `startDrag` / `move` / `endDrag` / `reduce`。
3. `app/src/test/java/io/legado/app/ui/highlight/SelectionHandleMachineTest.kt`
   物理 314 / 有效 248 行，21 个 `@Test`。覆盖拖起点柄、拖终点柄、起点越终点交换、终点越起点
   交换、钳到首、钳到尾、最小长度钳回（起点侧 / 终点侧）、超长度拒绝、负位置拒绝、零长度选区
   拒绝、初始负位拒绝、初始超长度拒绝、抬手回静止、幂等、连续两次拖动累积、交换后抬手归一、
   拒绝态不被后续拖动改写、事件归约序列、文本长度 1 拖动、静止态抬手保持静止。

### 预算（W20b）

- 档位：标准件。主件 R=7（公开入口 5：`idle` / `startDrag` / `move` / `endDrag` /
  `reduce`；sealed 分支 5；关键私有不变量 2：坐标闸先行、拒绝态无区间不被改写）。
- 脚本实测（`check-line-budget.py`）：state 件 R=8 有效 64、machine 件 R=5 有效 177、
  单测有效 248，三件均 IN-BAND；单测按覆盖面判、不按行。末行原文：
  `LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`。

### 常量锚点（W21）

- `MIN_SELECTION_LENGTH = 1`：兜底。规格切片全文检索「选区 / 手柄 / 码元 / 拖选 / 划选 /
  选中 / 最小长度」零命中，无规格行号可锚；取值理由：半开区间 `[start, end)` 至少容纳一个
  码元才构成可落档选区，空选区口径对齐 WB01
  `app/src/main/java/io/legado/app/ui/highlight/HighlightSpanResolver.kt` 的零长度拒绝；
  若规格后续补入选区长度口径，只改本常量一处。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/highlight/SelectionHandleState.kt`
  末行原文：`KOTLIN-LINT: PASS（1 个文件）`
- `python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/highlight/SelectionHandleMachine.kt`
  末行原文：`KOTLIN-LINT: PASS（1 个文件）`
- `python3 data_scripts/kotlin-syntax-lint.py app/src/test/java/io/legado/app/ui/highlight/SelectionHandleMachineTest.kt`
  末行原文：`KOTLIN-LINT: PASS（1 个文件）`
- `python3 data_scripts/check-core-purity.py`（无参全量）末行原文：
  `✓ core 纯净：719 个 .kt 无平台/androidx 与 ui 反向依赖`
- 禁项复核：三件无 `import android.*` / `androidx.*` / `io.legado.app.ui.*`（grep 0 命中）；
  无 `@Ignore`；未删既有测试；未改同包既有文件（含 WB01 / WB18 / WB32 各件）。

## 未验证项与交接

- 编译与单测未本地执行（禁本地编译红线），真值待 C 段编译闸、C2 单测闸复验；本单不声称通过。
- W22 同义实现冲突矩阵：

| 既有件 | 既有口径 | 本件口径 | 逐项差异 | 建议裁决 |
| --- | --- | --- | --- | --- |
| `app/src/main/java/io/legado/app/ui/highlight/HighlightSpanResolver.kt`（WB01） | 给定既有区间集合与新选区，裁决新增 / 覆盖 / 拆分 / 撤销 / 拒绝 | 本件只管单条选区两端手柄拖动的交换、钳回与最小长度保护，产出待落档区间 | 消费方向相反：本件产出选区几何，WB01 消费选区做落档裁决；不重叠、不重复实现 | 保留两层；接线顺序：手柄状态机 → SpanResolver，是否合并几何规则留 B 段裁决 |
| `app/src/main/java/io/legado/app/ui/highlight/HighlightRuleTransferMachine.kt`（WB18） | 规则条目导入校验 / 导出摘要 / 重名合并 | 不涉规则条目，无共享状态 | 域不同，仅同包 | 不合并 |
| `app/src/main/java/io/legado/app/ui/highlight/HighlightHitResolver.kt`（WB32） | 查询串包含匹配、命中去重排序、上下条定位 | 不做检索匹配，不维护命中列表 | 本件定位指针偏移，WB32 定位命中条目下标 | 不合并 |
| `core/src/main/java/io/legado/app/core/note/HighlightIntervalResolver.kt` | 同章多条高亮区间重叠 / 相邻 / 包含几何裁决内核 | 本件为单选区手柄拖动状态机，不裁多条叠压 | 分层不同：core/note 着色段序列，ui/highlight 拖动交互；区间半开口径一致 | 是否上收为一套几何内核留 B 段 / 调度层裁决，本件未改其文件 |
| `core/src/main/java/io/legado/app/core/select/WordBoundaryPicker.kt` | 长按落点选词、逐词 / 整句扩选，越界就近钳位 | 本件按指针偏移拖手柄，不做词界识别与就近选词 | 输入不同：词界落点 vs 手柄坐标；本件交换 / 钳回状态不被选词器覆盖 | 接线层：WordBoundaryPicker 定初始词区间，本件接后续手柄微调；不合并 |
| `app/src/main/java/io/legado/app/ui/widget/code/CodeView.kt:46`（`resolveSelectionHandleClearance`） | Android 平台文本视图手柄避让像素量算 | 纯 JVM 偏移状态机，不读 `Context` / 不量像素 | 平台绑定 vs 纯逻辑；符号名 `SelectionHandle` 仅词根相近 | 不合并；本件无平台依赖 |

- 边界口径登记：坐标闸先于交换 / 钳回判定；`position < 0` 落 `NEGATIVE_POSITION`，
  `position > textLength` 落 `POSITION_OUT_OF_RANGE`，拒绝态后续拖动不被改写；
  钳到首 = 起点柄落 0，钳到尾 = 终点柄落 `textLength`，最小长度钳回保持区间 ≥1 码元。
- 本件未接阅读页手势链路（按下 / 移动 / 抬手事件采样、手柄绘制与提示均在外层）；跨章选区、
  词界吸附、代理对（surrogate pair）边界对齐不在本单范围，留后续接线单。
- 越界登记：未改 `data_scripts/gen-acceptance-cards.py` 与任何 assets；A 线遗留改动未碰。
