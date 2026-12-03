# 写码 · highlight 跨页续接偏移换算（WB240）

## 交付

W19 三查结论：`grep -rn "CrossPageOffset\|PageOffset\|OffsetShift\|续接" app/src core/src` 命中的 `resetPageOffset` 均为阅读滚动位置口径，与本域无关；通读 `CrossPageHighlightMerger.kt`、`CrossPageHighlightState.kt`、`HighlightSpanResolver.kt`、`HighlightBulkChangeState.kt`、`HighlightBulkRecolor.kt` 正文，均未实现「同一段高亮跨两页时源页字符偏移换算到目标页、越界夹取到页界、跨段超限拒绝」，不等价，按单落码，未改任何既有件、未向既有类加 API。

| 文件 | 物理行 | 有效行 | 职责 |
| --- | --- | --- | --- |
| `app/src/main/java/io/legado/app/ui/highlight/CrossPageOffsetState.kt` | 108 | 36 | 不可变请求模型、六类 sealed 拒绝原因、`Mapped`/`Rejected` 密封状态与段数上限常量 |
| `app/src/main/java/io/legado/app/ui/highlight/CrossPageOffsetResolver.kt` | 128 | 83 | 纯函数换算：六类前置校验 → 目标页页首换算 → 页界夹取 → 残留标记；无 Android、无协程、无 IO |
| `app/src/test/java/io/legado/app/ui/highlight/CrossPageOffsetResolverTest.kt` | 263 | 204 | 19 个 `@Test`：主路径 6 + 六类拒绝 8 + 顺序/明细/夹取边界/常量 5 |

常量锚点（W21）：`CrossPageOffsetLimits.MAX_CROSS_PAGE_SEGMENTS = 3`。既有 `CrossPageHighlightState.kt:16` `MAX_FRAGMENT_COUNT=20`、`:22` `MAX_PAGE_SPAN=20` 属合并器批量口径（片段条数 / 页码跨度），与本件「单条高亮续接段数」不同域，不沿用其行号；规格切片未单列续接页数上限，3 为兜底取值（派单任务书设计规格上限），超出整段拒绝、不截断续接、不自动补页。

冲突矩阵（W22）：

| 既有件 | 既有口径 | 本件口径 | 逐项差异 | 建议裁决人 |
| --- | --- | --- | --- | --- |
| `CrossPageHighlightMerger.kt` / `CrossPageHighlightState.kt` | 片段集合批合并：页码定序、连续性核对、首尾直拼、缺口列出；批上限 20 片 / 20 页跨度 | 单条高亮续接：源页偏移 → 目标页区间换算、页界夹取、段数上限 3 | 输入面：片段清单 vs 源/目标页偏移与总长；产物面：合并文本/缺口页 vs 目标页区间+夹取量+残留标记；拒绝原因集互不重叠 | B 段接线时由 Merger 产出的连续片段逐段交本件换算，互不改口径 |
| `HighlightSpanResolver.kt` | 单章内选区与既有区间的新增 / 覆盖 / 拆分 / 撤销落档裁决 | 跨页续接偏移平移与夹取 | 域内重叠裁决 vs 跨页平移；本件不判区间重叠、不判五档标记优先级 | 不并存同口径；B 段接线后归外层编排分别调用 |
| `HighlightBulkChangeState.kt` / `HighlightBulkRecolor.kt` | 多选高亮批量换色与撤销变更记录 | 偏移换算与夹取 | 产物面：色档变更记录 vs 目标页偏移区间；本件不碰色档、不产撤销栈记录 | 无重叠，分域维持 |

## 自检

- 相位闸末行原文：`PHASE: A（A 段）｜必读 4 件齐=Y｜本段禁用件=docs/机制-子代理必读.md`
- 语法 lint 末行原文（3 件）：`KOTLIN-LINT: PASS（3 个文件）`
- 核心纯度闸末行原文：`✓ core 纯净：955 个 .kt 无平台/androidx 与 ui 反向依赖`
- 顶层查重 `--files` 末行原文：`TOP-LEVEL-DUP: PASS`
- 顶层查重 `--new-only` 末行原文：`TOP-LEVEL-DUP: PASS`
- 禁入 import 扫描（`android.*` / `androidx.*` / `io.legado.app.ui.book.*`）：三件零命中；`@Ignore`、`assertTrue(true)` 零命中；`@Test` 实测 19 个（`grep -c "@Test"`）。
- `git status`：本单仅 3 个未跟踪新件，无既有件改动；工作区其余 M/?? 条目为并行槽位产物，本单未触碰。

## 未验证项与交接

- 未编译、未跑单测：本棒禁本地编译与单测执行，红绿只认云端 CI（A 段机制 §1）。
- 换算口径「续接段从目标页页首起笔、原始长度取源页段长」为纯函数约定；若排版引擎实际续接带目标页内首偏移，B 段接线时需在请求模型补目标页起始锚点，本件预留 `targetStart` 字段位。
- 段数上限 3 为兜底取值，规格切片无条目；若后续规格给定续接页数上限，只改 `CrossPageOffsetLimits.MAX_CROSS_PAGE_SEGMENTS` 一处。
- 未接持久化、排版引擎与 UI 提示；残留页（`continuesToNext = true`）的下一页落点裁决归外层后续接线单。
