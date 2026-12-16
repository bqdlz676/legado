# wip/FONT 交付报告 · 五角色字体 token 补齐与接线

- 工作树：`scratch/wt-font`，分支 `wip/FONT`，基线 `43ebc9abd`（WAVEBASE）
- 范围：把规格切片-14 的五个字体角色从 token 补齐并接到真实消费点；不重做排版引擎，不动既有 TypeScale 阶梯签名。

## 1. 规格原文（逐字引用，未改写）

来源：`docs/落文-规格切片/切片-14-字体系统.md`，全文 7 行，第 7 行为角色一句话表，逐字如下：

> 十三、字体系统用途字体加载策略正文（宋体）Noto Serif SCfont-display: swap，预载首屏子集 ≤ 200KB标题思源宋体 SemiBold首屏阻塞，swap 不允许 FOIT注音小字Noto Sans SC Light 10sp延迟加载数字/年份Inter Tabular Nums极小子集 only numbers等宽（ID/编号）JetBrains Mono按需加载CJK subset：unicode-range 分片，正文常用 2500 字首屏子集 ≤ 200KB。

## 2. 现状盘点（动手前）

- 既有 `ui2/typo/metric/TypeScale.kt` 是**排版度量阶梯**，不是字体角色层：
  - 层级枚举 `TypeKind`：Title / Body / Caption / Annotation / Rubric（5 个排版层级，与规格五角色不是同一维度）。
  - 基准字号 sp：Title 18、Body 16、Caption 13、Annotation 11、Rubric 10；缩进 / 边距 / 行高倍率 / 字距由皮肤 `SkinSpec.type` 驱动。
  - 既有调用方：`TypoPreview`（Title/Caption/Rubric）、`AnnotationText`（Rubric）、`BodyText`（默认 Body）、`DropCap`（Body）、`RubyText`（Body）。本单**未改** TypeScale 签名与取值，上述调用方保持编译可用。
- `ui/font` 模块（HEAD 已在树内）已有五角色资产契约：`FontRole`（BODY_SERIF / TITLE_SERIF / LABEL_SANS / NUMBER_TABULAR / MONO），含加载策略、兜底档、候选资产、体积红线、注音 10sp；但它只管「资产能不能装上、装不上回落谁」，**没有** Compose TextStyle 层的族 / 字号 / 字重 / 字距 / 特性 token。
- `ui/book/read/ink/InkFonts.kt` 已是阅读层薄门面：五个 Compose 族槽位 + 五个 View 侧 Typeface 槽位，缺失时分别回落系统 Serif / SerifBold / SansSerif / SansSerif / Monospace，全程 runCatching，不崩不空字。
- 结论：缺的是「五角色排版 token 单源」及其在真实 Text 调用点的接线。

## 3. 五角色 token 表（单源：`ui2/typo/typeface/TypographyTokens.kt`）

| 角色 | token 键 | 兜底族档 FamilyHint | 设计字号 sp | 字重 | 字距 em | OpenType 特性 | 对应 FontRole |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 正文（宋体） | `TypographyTokens.BODY` | SERIF（回落系统 Serif） | 16 | Normal | 0.02 | — | BODY_SERIF |
| 标题（思源宋体 SemiBold） | `TypographyTokens.TITLE` | SERIF_BOLD（回落系统 Serif 加粗） | 18 | SemiBold | 0.01 | — | TITLE_SERIF |
| 注音小字 | `TypographyTokens.LABEL` | SANS（回落系统 SansSerif） | 10（绑 `FontRole.LABEL_SANS_SIZE_SP`，不写字面量副本） | Light | 0.02 | — | LABEL_SANS |
| 数字 / 年份 | `TypographyTokens.NUMBER` | SANS_TABULAR（回落系统 SansSerif） | 13 | Normal | 0 | `tnum`（fontFeatureSettings） | NUMBER_TABULAR |
| 等宽（ID/编号） | `TypographyTokens.MONO` | MONO（回落系统 Monospace） | 12 | Normal | 0 | — | MONO |

- 体积红线：`TypographyTokens.SUBSET_MAX_KB` 转发 `InkTokens.FONT_SUBSET_MAX_KB`（200.0KB），本层不另立常量。
- 族解析：`resolveFamily(token)` 按 FamilyHint 取 `InkFonts` 对应槽位；内置子集未注入时槽位已回落系统族。
- 样式拼装：`toTextStyle(token, color, sizeSp = token.designSizeSp)`，族 / 字重 / 字距 / 特性来自 token；颜色、行高、场景字号覆盖由调用方传入。

## 4. 真实接线点（file:line，均为改既有调用点的 style 参数）

标题角色（TITLE）：
- `app/src/main/java/io/legado/app/ui/components/dialog/DialogScaffold.kt:111` — 弹窗标题 `DialogHeader`，原 18.sp Serif + SemiBold 内联，改为 `TypographyTokens.toTextStyle(TITLE, …)`。
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReaderChrome.kt:111` — 阅读顶栏书名，15sp 既有字号覆盖，族 / 字重 / 字距取 TITLE。
- `app/src/main/java/io/legado/app/ui/components/list/ChapterRow.kt:139` — 目录行章节名，15sp 既有字号覆盖，族 / 字重 / 字距取 TITLE。

正文角色（BODY）：
- `app/src/main/java/io/legado/app/ui2/typo/render/BodyText.kt:50-51` — 排印正文组件，Title/Body 两个层级的族分别取 TITLE / BODY 槽位；字号、行高、字距仍走皮肤 TypeScale 阶梯（未改）。
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReaderChrome.kt:122` — 顶栏章节副行，13sp 既有字号覆盖，族 / 字距取 BODY。

数字 / 年份角色（NUMBER，tnum 等宽数字）：
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReaderChrome.kt:134` — 进度百分比 `progressText`，12sp 既有字号覆盖，携带 `tnum` 特性。

注音小字角色（LABEL，10sp）：
- `app/src/main/java/io/legado/app/ui2/typo/render/RubyText.kt:41` — 注音上标，sans Light 族 / 字重取 LABEL；行高 1.2 倍余量保留。

等宽角色（MONO，ID / 编号）：
- `app/src/main/java/io/legado/app/ui/components/list/SourceEditRow.kt:50` — 规则编辑行输入框，族取 MONO 槽位。
- `app/src/main/java/io/legado/app/ui/components/list/SourceEditRow.kt:61` — 同行占位文案，族取 MONO 槽位。

## 5. 字体资源核实与 fallback 方案

### 5.1 资源核实（`git ls-tree -r HEAD` 核对，未伪造字体文件）

HEAD 树内 `app/src/main/assets/fonts/` 已随包打包五个子集（口径见 `manifest.json`，状态 GENERATED，OFL-1.1）：

| 角色 | 打包文件 | 字节 | 约 KB | 红线 |
| --- | --- | --- | --- | --- |
| BODY_SERIF | NotoSerifSC-Regular.otf | 149760 | ≈146.2 | ≤200KB |
| TITLE_SERIF | NotoSerifSC-SemiBold.otf | 151492 | ≈147.9 | ≤200KB |
| LABEL_SANS | NotoSansSC-Light.otf | 106648 | ≈104.1 | — |
| NUMBER_TABULAR | Inter-TabularNumbers.ttf | 2952 | ≈2.9 | ≤20KB |
| MONO | JetBrainsMono-Regular.ttf | 6592 | ≈6.4 | — |

说明：本工作树是部分检出，`assets/fonts/` 目录在磁盘上未落盘属物化噪音；资源是否存在以 HEAD 树 / manifest 为准。manifest 另注：正文 OTF 在 200KB 红线内实测裁 653 字（146KB），规格 2500 字为 web/woff2 口径目标字段保留，未覆盖字由系统 serif 兜底。

### 5.2 无字体资源时的 fallback（不崩、不空字）

- 解析链：`FontRegistry.resolve` → 候选匹配 → 体积红线 → 句柄构造；缺失 / 超体积 / 损坏 / 未初始化全部落 `FontLoadResult` 兜底分支，不向外抛。
- Compose 侧：`InkFonts` 五个取用 getter 在槽位为 null 时回落 `FontFamily.Serif / Serif / SansSerif / SansSerif / Monospace`；本单 token 的 `resolveFamily` 直接复用该门面，不另写兜底。
- View 侧：`InkFonts.viewTypeface / viewTypefaceBold / viewSansTypeface / viewNumberTypeface / viewMonoTypeface` 回落 `Typeface.SERIF / SERIF_BOLD / SANS_SERIF / SANS_SERIF / MONOSPACE`。

### 5.3 首屏预算条款在 Android 侧的等价物与缺口

- `font-display: swap` / 不允许 FOIT：Android 无浏览器文本期概念；等价物是「内置子集未就绪期间系统族立即可见」——`InkFonts` 两级兜底保证首屏不出现空白字，加载策略枚举 `PRELOAD_SWAP / BLOCKING_TITLE / LAZY / ON_DEMAND` 在 `ui/font` 收口。标题首屏阻塞、注音延迟、数字 / 等宽按需的编排语义由策略枚举承载，本单 token 只消费角色。
- `unicode-range` 分片：Android 无 CSS unicode-range；等价物是 assets 子集 + `FontRole.candidateAssets` 优先级探测，未覆盖字回落系统族（荣耀 WIN / HarmonyOS 含全量 CJK）。
- 缺口（未在本单实现）：可下载字体（androidx `FontRequest` / `res/font` XML provider，Google Fonts 或 CDN 子集）未接入；当前五字体随包打包。若后续要减包体，再接 provider 或运行时下载子集，token 角色键不变。

## 6. 单测（JVM，`app/src/test/java/io/legado/app/ui2/typo/typeface/TypographyTokensTest.kt`）

- `five roles are present with non empty family size weight`：五角色在册，族档 / 字号 / 字重 / 备注非空，字重 100..900。
- `number role carries tabular nums feature`：NUMBER 携带 `tnum`，featureSettings 含 tnum，特性恰一项。
- `label role fixed at ten sp`：LABEL 字号绑 `FontRole.LABEL_SANS_SIZE_SP`，=10sp，不写 10 字面量副本。
- `font role names map to existing FontRole entries`：五个 `fontRoleName` 均回查到 `FontRole.entries`。
- `fallback family hints are legal enumerated values`：兜底族档均为合法 `FamilyHint` 枚举值（无资源时 fallback 合法）。
- `each role resolves to its spec family hint`：五角色族档与规格一一对应。
- `subset budget forwards ink token`：`SUBSET_MAX_KB` 等于 `InkTokens.FONT_SUBSET_MAX_KB`。

既有测试保留未动：`ui2/typo/TypeScaleTest.kt`、`ui/font/*` 契约 / 注册表测试。

## 7. 二阶 / 三阶影响推演

- 阅读页渲染性能：`resolveFamily` 取的是 `InkFonts` 已缓存槽位，组合期不做资产 IO；`tnum` 特性串随 TextStyle 携带，不增加布局测量成本。未在热路径引入新的协程 / 磁盘读取。
- 既有 TypeScale 调用方：TypeScale 签名、取值、皮肤阶梯零改动；`BodyText` 只增补族来源，字号 / 行高 / 字距仍由皮肤 `typeFor` 决定，原有缩放与缩进行为不变。既有 TypeScaleTest 全部继续适用。
- 包体：本单未新增任何字体二进制，也未新增第三方依赖；五个子集沿用 HEAD 既有 assets。
- 后续字体接入成本：族 / 字重 / 字距 / 特性已收口到 `TypographyTokens`，且与 `FontRole` 角色名双向回查；后续调字号、换族、补特性只改 token 一处。
- 风险与反例：若某角色内置子集缺失而系统族不含对应字形，显示会回落系统族（可接受降级，不空白不崩）；`tnum` 只在支持该特性的字体上生效，回落系统 sans 时等宽数字不保证等宽——属既定兜底语义，不阻断阅读。

## 8. 未闭合项

- 其余未接线组件里的散落族字面量（如 DialogScaffold 副行 SansSerif、ChapterRow VideoChip Serif、其余 ink 面板内联 `FontFamily` / sp）本单未收口，留后续单逐步迁到 token。
- 可下载字体 provider（`FontRequest` / res/font XML）未接入。
- `RubyText` 注音字号仍按正文 0.5 倍缩放（既有比例保留），未固定死 10sp；token 默认值为 10sp。
- 本地编译 / 单测执行：**未执行**（铁律 R1，编译与单测只由云端 CI 判定）。
- CI 结果：推送前未知；以云端 CI 绿红为准。

## 9. 提交与 push 对账

- 基线：`43ebc9abd`。
- 新增 / 修改文件（精确路径，`git add` 只加这些）：
  - `app/src/main/java/io/legado/app/ui2/typo/typeface/TypographyTokens.kt`（新增）
  - `app/src/test/java/io/legado/app/ui2/typo/typeface/TypographyTokensTest.kt`（新增）
  - `app/src/main/java/io/legado/app/ui/components/dialog/DialogScaffold.kt`（改）
  - `app/src/main/java/io/legado/app/ui/book/read/ink/InkReaderChrome.kt`（改）
  - `app/src/main/java/io/legado/app/ui/components/list/ChapterRow.kt`（改）
  - `app/src/main/java/io/legado/app/ui/components/list/SourceEditRow.kt`（改）
  - `app/src/main/java/io/legado/app/ui2/typo/render/BodyText.kt`（改）
  - `app/src/main/java/io/legado/app/ui2/typo/render/RubyText.kt`（改）
- HEAD commit：`bcec1d3362e439f55cbd04baec2dc83be88b25a5`（父提交 `43ebc9abd`）。
- push 对账：push 前 `git ls-remote origin wip/FONT` 为空（远端无此分支）；`git push origin HEAD:wip/FONT` 一次成功，新建分支；push 后复查远端 `refs/heads/wip/FONT` = `bcec1d3362e439f55cbd04baec2dc83be88b25a5`，与本地 HEAD 一致。
- 提交路径：普通 commit 挂起（遗留 0 字节 index.lock），按 R10 走 `write-tree → commit-tree → update-ref`；diff-tree 核对仅含上述 9 个文件，无删除、无越界改动。
- CI：本地编译 / 单测**未执行**（R1）；CI 绿红以云端为准，推送前结果未知。

## 10. 收口（对 bcec1d336 的追加提交，wip/FONT 第二笔）

### 10.1 注音小字固定 10sp（任务一）

- `app/src/main/java/io/legado/app/ui2/typo/render/RubyText.kt`
  - 改前：`rubySizeSp = body.fontSizeSp * RUBY_SCALE`（正文 0.5 倍随正文缩放，`RUBY_SCALE = 0.5f`）。
  - 改后：`val rubySizeSp = resolveRubySizeSp(body.fontSizeSp, TypographyTokens.LABEL.designSizeSp)`，注音取 LABEL 角色设计字号（绑 `FontRole.LABEL_SANS_SIZE_SP`，=10sp，独立角色）；删除 `RUBY_SCALE` 常量。
  - 新增 internal 纯函数 `resolveRubySizeSp(bodySizeSp: Float, labelSizeSp: Float): Float`：`labelSizeSp.coerceAtMost(bodySizeSp)` 兜底不放大到超过正文，再 `coerceAtLeast(8f)` 托底可读性下限 8sp。
- 单测（新增 `app/src/test/java/io/legado/app/ui2/typo/render/RubyTextTest.kt`）：
  - `ruby keeps label ten sp when body is twenty sp`：正文 20sp → 注音 = LABEL 角色字号（不随正文放大）。
  - `ruby does not exceed body and stays above floor at twelve sp`：正文 12sp → 注音 ≤ 12sp 且 ≥ 8sp，仍取角色字号。
  - `ruby capped to body when body extremely small`：正文 9sp → 注音封顶 9sp，不超过正文，≥ 8sp 下限。

### 10.2 散落字面量收口（任务二，仅限已接线五角色近邻目录）

映射规则（族只换族，站点既有字号 / 字重 / 颜色 / 行高全部保留，不做整样式替换）：
- `FontFamily.Serif` 正文 / 选项 / 条目 → `TypographyTokens.resolveFamily(TypographyTokens.BODY)`；标题 / 分区名 / 封面名 / 章节名 → `TITLE`。
- `FontFamily.SansSerif` 副题 / 标签 / 芯片 / 动作 / 箭头 → `TypographyTokens.resolveFamily(TypographyTokens.LABEL)`。
- `FontFamily.Monospace` → `TypographyTokens.resolveFamily(TypographyTokens.MONO)`。
- 每个改动件补 `import io.legado.app.ui2.typo.typeface.TypographyTokens`，并移除已不再使用的 `androidx.compose.ui.text.font.FontFamily` 导入；`InkFonts.kt` 为族槽位生产者门面，其系统族回落字面量保留不动（R7 生产者侧）。

逐处 file:line（改前 → 改后）：

- `ui/components/list/ChapterRow.kt`：155 `SansSerif`→LABEL；166 `SansSerif`→LABEL；219 `Serif`→TITLE（视频章节卡标题）。
- `ui/components/list/ChipRow.kt`：55 `SansSerif`→LABEL。
- `ui/components/list/ChoiceRow.kt`：129 `Serif`→BODY；147 `SansSerif`→LABEL；178 `SansSerif`→LABEL；277 `SansSerif`→LABEL（箭头）。
- `ui/components/list/CoverCell.kt`：91 `Serif`→TITLE（封面名）。
- `ui/components/list/GroupHeaderRow.kt`：84 `Serif`→TITLE（分组头）；111 `SansSerif`→LABEL；147 `SansSerif`→LABEL；165 `SansSerif`→LABEL。
- `ui/components/list/InfoRow.kt`：125 `Serif`→BODY；138 `SansSerif`→LABEL；161 `SansSerif`→LABEL；176 `SansSerif`→LABEL；315 `SansSerif`→LABEL。
- `ui/components/list/MangaPageRow.kt`：215 `SansSerif`→LABEL；230 `SansSerif`→LABEL；253 `Serif`→TITLE（页边标题）。
- `ui/components/list/PlainTextRow.kt`：86 `Serif`→BODY。
- `ui/components/list/RssArticleRow.kt`：113 `Serif`→TITLE（文章标题）；125 `SansSerif`→LABEL；190 `Serif`→TITLE（次图标题）；204 `SansSerif`→LABEL。
- `ui/components/list/TextCard.kt`：69 `Serif`→BODY；82 `SansSerif`→LABEL。
- `ui/book/read/ink/InkReaderChrome.kt`：299 `InkFonts.composeFamily`→BODY；338 `InkFonts.composeFamily`→BODY；425 `InkFonts.composeFamily`→BODY（改走 token 解析，不再直连门面）。
- `ui/book/read/ink/D20PanelCommon.kt`：49 `Serif`→TITLE（区块小标题）。
- `ui/book/read/ink/CharSheetSections.kt`：223 `Serif`→TITLE（分区名）；237 `Serif`→BODY（释义正文）。
- `ui/book/read/ink/D20CandlePanel.kt`：242 / 278 / 305 / 414 / 491 `Serif`→BODY。
- `ui/book/read/ink/D20CompareEntryPanel.kt`：40 `Serif`→BODY。
- `ui/book/read/ink/D20ModePanel.kt`：78 / 116 / 125 `Serif`→BODY。
- `ui/book/read/ink/D20SharePanel.kt`：55 / 63 / 73 `Serif`→BODY。
- `ui/book/read/ink/D20TimerPanel.kt`：58 / 67 / 96 / 127 / 138 `Serif`→BODY。
- `ui/book/read/ink/D20TocPanel.kt`：56 `Serif`→BODY（已读标记）。
- `ui/book/read/ink/InkBookSearchPanel.kt`：65 / 86 / 95 / 130 `Serif`→BODY。
- `ui/book/read/ink/InkContentEditEditor.kt`：114 `Serif`→BODY。
- `ui/book/read/ink/InkContentEditFooter.kt`：100 `Serif`→BODY。
- `ui/book/read/ink/InkContentEditSheet.kt`：257 `Serif`→BODY；286 `Serif`→TITLE（放弃确认卡标题）。
- `ui/book/read/ink/InkContentEditInputs.kt`：71 `Serif`→TITLE（标题输入）；101 `Serif`→TITLE（标题输入）；89 / 137 / 184 / 212 / 223 / 247 / 269 `Serif`→BODY。
- `ui/book/read/ink/InkFootnoteOverlay.kt`：78 / 94 `Serif`→BODY。
- `ui/book/read/ink/InkFootnotePanel.kt`：43 / 53 `Serif`→BODY。
- `ui/book/read/ink/InkHighlightNotePanel.kt`：94 / 102 / 115 / 137 `Serif`→BODY。
- `ui/book/read/ink/PersonSheetSections.kt`：384 `Serif`→TITLE（分区名）；416 / 442 / 452 `Serif`→BODY。
- `ui/book/read/ink/ReaderSheetOverlay.kt`：157 / 248 / 258 / 271 `Serif`→BODY。
- `ui/components/dialog/DialogScaffold.kt`：122 `SansSerif`→LABEL；189 / 222 / 252 / 304 / 349 / 359 / 389 / 501 `Serif`→BODY；398 `SansSerif`→LABEL；523 `Monospace`→MONO、否则 `Serif`→BODY；534 `Monospace`→MONO、否则 `Serif`→BODY；560 `SansSerif`→LABEL。

sp 字面量：本轮未新增任何内联角色字号 sp；既有场景字号覆盖（15/13/12sp 等）按上一笔交付口径保留在站点，角色设计字号单源仍在 `TypographyTokens`。

### 10.3 守护测试（任务三）

- `app/src/test/java/io/legado/app/ui2/typo/typeface/TypographyTokensTest.kt` 新增 `roles satisfy size family weight invariants`：
  - 区间守卫：BODY 14–24sp、TITLE 16–34sp、LABEL = `FontRole.LABEL_SANS_SIZE_SP`（=10sp，不写 10 字面量副本）、NUMBER 10–20sp、MONO 10–20sp，越界即失败。
  - 两两不冲突：五角色 `familyHint` 互异、`role` 键互异；字重均落在 100..900。
  - 断言全部绑真实 token 常量（`TypographyTokens.BODY` 等），区间阈值为测试内守卫边界。

### 10.4 二阶 / 三阶影响推演

- 阅读页排版：族解析经 `InkFonts` 已缓存槽位，组合期不触发资产 IO / 磁盘读取；站点字号、行高、字距、字重未改，段落度量与翻页行为不变。
- 注音可读性：注音固定 10sp，不再随正文缩到 5 倍以下；正文极小时封顶兜底，避免注音字压过正文；8sp 下限保证极小档仍可读。
- 既有 TypeScale 调用方：`TypeScale` 签名 / 取值 / 皮肤阶梯零改动；`BodyText` 仅族来源走 token，字号 / 行高 / 字距仍由皮肤 `typeFor` 决定，既有缩放与缩进行为不变；旧 `TypeScaleTest` 继续适用。
- 通用组件复用面：本次标题族（TITLE / SemiBold 槽）只接到显式标题 / 分区名 / 封面名 / 章节名；功能型条目正文一律落 BODY，避免把列表行误抬成粗标题。若后续把 BODY 槽文字误挂 TITLE，视觉会偏粗，需在接线点复核。
- 包体 / 依赖：本轮未新增字体二进制、未新增第三方依赖；五子集沿用 HEAD 既有 assets。

### 10.5 未闭合项

- 其余仍内联 `FontFamily.*` 的通用组件 / 对话框 / viewlayer / inkslate 未迁到 token（本单只收五角色近邻目录）：`ui/components/` 根下 `HandleFileSheet、InkBottomSheet、InkButton、InkCard、InkEmptyState、InkHalfSheet、InkToast、SelectionActionBar、Timeline、ToolScaffold`；`ui/components/dialog/` 下 `BookMemoDialog、BookmarkDialog、ChangeBookSourceDialog、ChangeChapterSourceDialog、ChangeCoverDialog、ClickActionConfigDialog、ContentEditDialog、CustomGroupDialog、DownloadChoiceDialog、EditSettingsDialog、EditTextDialog、GroupEditDialog、RuleSubEditDialog、ServerConfigDialog、SleepTimerDialog、SourcePickerDialog、TextContainerDialog、TocRulePickerDialog、VariableDialog、VideoSettingsDialog、WaitOverlay、WebViewContainer`；`ui/components/inkslate/InkSlateCanvas、InkSlateToolbar`；`ui/components/viewlayer/ViewLayerBars、ViewLayerChoice、ViewLayerControls、ViewLayerScreens、ViewLayerVideo`。
- 可下载字体 provider（`FontRequest` / res/font XML）仍未接入；当前五字体随包打包。
- 本地编译 / 单测执行：**未执行**（R1，编译与单测只由云端 CI 判定）。
- CI 结果：推送前未知；以云端 CI 绿红为准。

### 10.6 提交与 push 对账

- HEAD commit：待 push 后回填。
- push 对账：待 push 后回填（`git ls-remote origin wip/FONT` 前后核对）。
- CI：本地编译 / 单测**未执行**；绿红以云端为准。
