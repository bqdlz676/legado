# 写码-highlight-五档标记裁决器（WB01）

## 交付

- `app/src/main/java/io/legado/app/ui/highlight/HighlightMark.kt`（51 行）：五档标记枚举，每档含显示名、语义、设计 token 色名（只引 token 名，不写裸色值）、优先级与两两互斥口径；P-18 口径古籍与现代文共用同一套五档。
- `app/src/main/java/io/legado/app/ui/highlight/HighlightSpanResolver.kt`（252 行）：纯逻辑裁决器，输入既有区间集合与新选区，输出 sealed 结果（新增 / 覆盖 / 拆分 / 撤销 / 拒绝并给原因）；处理重叠、相邻不合并、包含、跨段落、超长选区、空栈撤销、零长度、越界下标与畸形既有区间。
- `app/src/test/java/io/legado/app/ui/highlight/HighlightSpanResolverTest.kt`（413 行，27 个 `@Test`）：五条裁决分支各有主路径用例，空选区 / 零长度 / 越界 / 倒置 / 超长 / 跨段落 / 空栈 / 未命中 / 畸形区间各有边界用例；断言落到具体坐标、档位与拒绝原因。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/highlight/HighlightMark.kt` 末行原文：`KOTLIN-LINT: PASS（1 个文件）`
- `python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/highlight/HighlightSpanResolver.kt` 末行原文：`KOTLIN-LINT: PASS（1 个文件）`
- `python3 data_scripts/kotlin-syntax-lint.py app/src/test/java/io/legado/app/ui/highlight/HighlightSpanResolverTest.kt` 末行原文：`KOTLIN-LINT: PASS（1 个文件）`
- `python3 data_scripts/check-core-purity.py` 末行原文：`✓ core 纯净：641 个 .kt 无平台/androidx 与 ui 反向依赖`
- 主件两个新文件 `import android.*` / `androidx.*` / `io.legado.app.ui.*` 命中 0；单测仅引 `org.junit` 与 `java.io.File`。

## 未验证项与交接

- 编译与单测未本地执行（禁本地编译红线），真值待 C 段编译闸、C2 单测闸复验。
- `MAX_SELECTION_LENGTH = 500` 为兜底取值（规格未单列单条高亮长度上限），理由是一屏半正文量级防整章误划；若规格切片另有口径，B 段对照核定后改本常量一处。
- 既有 `core/note/HighlightIntervalResolver.kt`（W174）已是一套区间扫线裁决内核，与本件几何口径相近但分层不同（core/note 着色段序列 vs ui/highlight 落档裁决）；是否合并为一套内核留 B 段裁决，本件未改动其文件。
- 裁决器尚未接 Compose 阅读页选区链路；五档枚举与既有 `BookHighlight.style` / `HighlightRule` 规则样式的映射属后续接线单，本件未改既有实体。
- 跨段落判定以选区 `chapterKeys` 是否多于一个为准；段落级归并（如跨章选区拆分落档）本件不处理，留接线层。
