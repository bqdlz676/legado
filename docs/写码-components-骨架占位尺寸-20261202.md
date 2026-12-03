# 写码 · components · 列表骨架占位尺寸映射（WB290）

## 交付

新增三件，未改任何既有件；顶层类型带 `SkeletonSpec*` 前缀，纯 Kotlin / 纯 JVM，不读 DisplayMetrics。

| 文件 | 物理行 / 有效行 | 职责 |
|---|---|---|
| `app/src/main/java/io/legado/app/ui/components/SkeletonSpecState.kt` | 202 / 52 | 状态机模型：输入快照、sealed 终态（Resolved / Rejected）、拒绝原因码、末行对齐相位、集中默认常量与事件 |
| `app/src/main/java/io/legado/app/ui/components/SkeletonSpecMapper.kt` | 159 / 103 | 纯函数映射器：固定序校验六类边界，反算卡宽 / 行高 / 行高比 / 末行对齐，含事件归约与 dp→px 换算 |
| `app/src/test/java/io/legado/app/ui/components/SkeletonSpecMapperTest.kt` | 280 / 188 | 单测 22 个 `@Test`，覆盖全部拒绝分支、整行铺满、末行靠左缘、幂等、事件入口、密度换算与留痕 |

行数预算（W20b，`check-line-budget.py`）：State light R=3、Mapper light R=3、Test R=1，三件均 IN-BAND，无超档；合计物理 641 行。

**W21 常量锚点**
- 默认列数 `DEFAULT_COLUMN_COUNT=3`：`docs/落文-规格切片/切片-25-卡片设计规格.md:27`（典籍竖卡「栅格 3 列间距 8dp」）。
- 默认间距 `DEFAULT_SPACING_DP=8`：同文件 `:27`（栅格档 8dp）；通用横卡间距 12dp 见 `:16`，本件默认走栅格档。
- 默认边距 `DEFAULT_SIDE_MARGIN_DP=12`：同文件 `:30`（专题横条「左右各 12dp 边距」）。
- 行高比 / 卡宽 / 行高：规格未给骨架占位的宽高比常数；行高比由入参（内容高、行数、卡宽）派生算得，本件不自持比例常量（兜底理由：切片-25 给的是实卡固定 dp 高或屏高比例，骨架总高由宿主注入，派生量不登记为规格常数）。

**W19 撞车三查结论（不等价，落码）**
- `ui/components/InkCard.kt:161` `CardLoadingSkeleton`：单卡内部固定 0.6 / 0.85 宽比横条与固定 dp 高，无列表网格视口宽→列宽映射、无行高比、无末行对齐。
- `ui/main/GridColumnResolver.kt`：按目标卡宽反推实卡列数并夹取到上下限；不算骨架行高 / 边距 / 末行对齐，列数口径与本件不同。
- 其余 grep 命中（placeholder 文案、占位色值、导出占位引用）均为文案 / 字段占位，无几何尺寸映射实现。

## 自检

- 语法 lint（`python3 data_scripts/kotlin-syntax-lint.py` 三件）末行原文：
  `KOTLIN-LINT: PASS（3 个文件）`
- core 纯度（`python3 data_scripts/check-core-purity.py` 无参全量）末行原文：
  `✓ core 纯净：997 个 .kt 无平台/androidx 与 ui 反向依赖`
- 行数预算（`python3 data_scripts/check-line-budget.py` 三件）末行原文：
  `LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`
- 顶层查重 `--files` 末行原文：`TOP-LEVEL-DUP: PASS`（被检查文件 3，新件无同包重名；历史既有债 4 组不阻断）。
- 顶层查重 `--new-only` 末行原文：`TOP-LEVEL-DUP: PASS`（被检查文件 6，含并发会话新件；本件三件无重名）。
- 禁项扫描：无 `import android.*` / `androidx.*`（Mapper 仅 `kotlin.math.roundToInt`，测试仅 `org.junit.*`；State 零 import）；无 `@Ignore`、无 `assertTrue(true)`。
- 单测计数：`grep -c "@Test"` = 22（≥16 达标）。
- 夹具数值经 Python 参考实现预演（W23，仅算术对账，非编译 / 单测验证）：A 卡宽 106 / 2 行 / 行高 160 / 末行 3 铺满 / 末行宽 334；B 末行 2 靠左缘 / 末行宽 220；C 卡宽 139 / 行高 120 / 末行 1 / 末行宽 139；单项单列卡宽 268。

## 未验证项与交接

- 未本地编译、未跑单测（禁本地编译 / 禁跑单测）；编译与单测红绿只认云端 CI，待 B 段验证。
- 本件为纯几何内核，未接 Compose 接线层；骨架灰块配色、扫光动画归 `InkCard` / 组件接线域，本件不派生色值。
- **W22 冲突矩阵（分域：本件只算骨架占位几何尺寸）**

| 既有件 | 既有口径 | 本件口径 | 差异 / 建议裁决人 |
|---|---|---|---|
| `ui/components/TabStripCenterResolver.kt` | 页签条选中项横向滚动居中偏移与两端夹取 | 给定列数下反算骨架卡宽 / 行高 / 行高比 / 末行对齐 | 一为横向滚动偏移，一为网格占位几何；无重叠，B 段接线时勿复用其偏移口径 |
| `ui/components/ComponentPalette.kt` | 12 色 / 圆角 / 时长 / 弹簧 token 唯一来源 | 不算颜色、不派生色值、不重复登记圆角 | 骨架灰块颜色与圆角由接线层读 Palette；本件只出 px 几何 |
| `ui/main/CoverLoadPriorityPlanner.kt` | 封面请求可见优先 / 失败降权 / 入队次序与淘汰 | 不排请求队列、不碰解码缓存 | 域不同：请求次序 vs 占位尺寸；无同义并存 |
| `ui/card/CardElevationStacker.kt` | 卡片层级圆角内缩与阴影强度逐层衰减 | 不算层级、不算阴影强度 | 域不同：叠层衰减 vs 平铺占位；无同义并存 |
| `ui/main/GridColumnResolver.kt` | 实卡按目标卡宽反推列数并夹取到 [min,max] | 列数由入参给定，不推算列数、不夹取，只反算骨架几何 | 相邻域：实卡列数自适应 vs 骨架占位尺寸；若 B 段需「骨架与实卡同列数」，由接线层把 Resolver 列数传入本件，勿在本件内复用其台账 |

- 并发会话留痕（非本件改动，未回滚）：`git status` 见 `M splash/SplashGateJudgerTest.kt` 及 `ui/video/PlayerAutoHide*` 三件与一份 video 报告；本件三件均为未跟踪新件，未改任何既有入库文件。
- 未决：默认列数 / 间距 / 边距锚定典籍竖卡 3 列档；若后续骨架用于横卡 / 通栏档，接线层应按切片-25 对应条目覆盖入参，不改动本件默认常量。
- `check-type-duplicates.py` 扫描根仅 `core/`，本件三件在 `app/` 不在其扫描根；其 FAIL（冲突 129）为既有 core 惯例名 / 副本债，非本件引入，本件未在该闸登记新副本。
