# 写码 · components · 页签选中项滚动居中偏移（WB282）

## 交付

W19 三查结论：不等价，落码。既有件未覆盖「选中页签居中偏移 / 首尾边距夹取 / 总宽不足一屏
不滚动」三项语义，逐条对照如下。

- `app/src/main/java/io/legado/app/ui/book/source/edit/SourceEditScreen.kt:346-362`
  既有 `TabRow` 只是 `horizontalScroll` 的 `Row` + `spacedBy(8.dp)`，无居中偏移计算、
  无边距夹取、无总宽不足一屏判定。
- `app/src/main/java/io/legado/app/ui/book/read/paragraph/ParagraphReadView.kt:337`
  `scrollToItem` 为 RecyclerView 章节定位，与页签横向居中无关。
- `app/src/main/java/io/legado/app/help/BottomBarSkinManager.kt:490`
  `centerOnSquare` 为 Bitmap 居中裁剪，无关。
- `ui/components`、`ui/theme` 两目录 grep `Tab / Scrollable / scrollTo / centerOn /
  TabRow` 仅命中注释提及，无居中滚动实现件。

新增三件（均纯 Kotlin，零平台依赖；顶层类型带 `TabStripCenter*` 前缀）：

1. `app/src/main/java/io/legado/app/ui/components/TabStripCenterState.kt`
   物理 148 行 / 有效 40 行（light，R=3）。状态机模型：夹取相位枚举、拒绝原因码、
   sealed 终态 `Resolved / Rejected`、`Select` 事件；六类边界语义写进 KDoc。
2. `app/src/main/java/io/legado/app/ui/components/TabStripCenterResolver.kt`
   物理 169 行 / 有效 120 行（light，R=2）。纯函数解析器：固定序校验 → 总宽判定 →
   居中理想偏移 → 两端夹取；`resolve` 入口 + `reduce` 事件归约。
3. `app/src/test/java/io/legado/app/ui/components/TabStripCenterResolverTest.kt`
   物理 306 行 / 有效 236 行（test，R=1）。22 个 `@Test`：5 类拒绝态各 ≥1、四档
   相位各 ≥1、幂等与事件入口各 1、边界夹具手算值断言。

W21 常量口径：本件不持有 dp / px 规格常量，宽度、内边距、间距全部由入参传入；
入参默认 0 为算术恒等默认（非规格取值，兜底理由：纯函数无密度换算，零值不产生几何
偏移）。既有条带口径锚点：内边距 `SourceEditScreen.kt:351`（horizontal 16.dp /
vertical 6.dp）、页签间距 `SourceEditScreen.kt:352`（spacedBy 8.dp）、最小点击区
`InkButton.kt:165`（heightIn min 44.dp，本件不消费高度，仅留口径锚点）；调用方按
锚点换算 px 后传入，本件不自造尺寸。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py <三件>` 末行原文（逐件）：
  - `KOTLIN-LINT: PASS（1 个文件）`
  - `KOTLIN-LINT: PASS（1 个文件）`
  - `KOTLIN-LINT: PASS（1 个文件）`
- `python3 data_scripts/check-core-purity.py` 末行原文：
  - `✓ core 纯净：997 个 .kt 无平台/androidx 与 ui 反向依赖`
- 顶层查重 `--files` 末行原文：`TOP-LEVEL-DUP: PASS`
- 顶层查重 `--new-only` 末行原文：`TOP-LEVEL-DUP: PASS`
- 禁导入复核：三件无 `import android.*` / `import androidx.*`；无 `@Ignore`、
  无 `assertTrue(true)`。
- `git status` 单次核对：三件已由主控入库，工作区无既有件改动；本单未跑编译、未跑单测。

## 未验证项与交接

未验证项（待 B / C 段云端 CI 验证，本机未编译、未执行单测）：

- 编译通过与否、22 个 `@Test` 是否全绿，只认云端 CI；本件未本地 gradle / kotlinc。
- 居中偏移的整数除法口径（中心与视口中心均向下取整）在真实密度换算后的像素对齐表现，
  待接线层接入 Compose `ScrollState` 后由视觉段核对。

W22 冲突矩阵（本件只算滚动偏移数值，不越界到下列各域）：

| 既有件 | 路径 | 本件口径 | 分域差异 | 建议裁决 |
| --- | --- | --- | --- | --- |
| ComponentFeedbackChain | `core/src/main/java/io/legado/app/core/component/ComponentFeedbackChain.kt` | 手势事件归并成反馈帧序列与动效档位 | 本件不读手势相位、不产出动效档位，只消费调用方给定的选中索引与几何宽度 | B 段接线时确认条带选中态来源，不在本件内接手势链 |
| ComponentPalette | `app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt` | 12 色语义 token 唯一来源 | 本件不算颜色、不派生色值、不读透明度系数 | 无需裁决；配色改动归配色件 |
| StickyHeaderJudger | `app/src/main/java/io/legado/app/ui/sheet/StickyHeaderJudger.kt` | 面板表头吸顶 / 回弹相位判定 | 本件只算页签横向居中偏移，不出吸顶、滞回、回弹相位 | 无需裁决；两类滚动相位不互通 |
| ShelfRowPacker | `core/src/main/java/io/legado/app/core/shelf/ShelfRowPacker.kt` | 书架条目按行 / 页切半开区间与余位 | 本件不切行、不分页，只给单条横向目标偏移 | 无需裁决；排布区间归架位件 |

交接：条带接线（Compose `horizontalScroll` + `ScrollState` 按本件 `offset` 滚动）
归后续 UI 接线单；本件不持有滚动状态、不驱动动画。
