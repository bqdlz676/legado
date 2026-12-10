FORMAT: v1.1
RECEIPT: W899 | 新建 2 | 改动 2 | 测试 9 | 判废 0 | 对照组 0

① 阅读页高亮入口：`app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt::setContent`
   — 页面内容落槽后调 `upHighlight()`；可视窗口 0..last 逐页取章节区间、列规格与命中样式。
② 高亮区间计算（被替换点）：`app/src/main/java/io/legado/app/help/HighlightMatcher.kt::resolve`
   — 旧列内拼装循环 `style = HighlightStyle.merge(style, range.style)` 已移除；列级命中收集为
     `HighlightWire.HitStyle` 清单，裁决统一交 `HighlightWire.resolveColumn`，不留旧拼装兼容层。
③ 跨页合并接线：`ContentTextView.kt::reconcileWindowSlices` →
   `app/src/main/java/io/legado/app/help/HighlightWire.kt::reconcile` →
   `app/src/main/java/io/legado/app/ui/highlight/CrossPageHighlightMerger.kt::merge`
   — 同一高亮在可视窗口各页的切片按高亮分组，跨 ≥2 页的组进合并器做连续性核对与首尾直拼；
     Merged / HasGap / Rejected 三态原样保留，缺口页逐条列出，不静默补页。
④ 叠加混色接线：`HighlightWire.kt::resolveColumn` → `HighlightWire.kt::blend` →
   `app/src/main/java/io/legado/app/ui/highlight/HighlightBlendCalculator.kt::blend`
   — 重叠图层按 `1 − ∏(1 − aᵢ)` 乘性叠合，归并生效档；合成不透明度折到基底层 fill / textColor alpha。
⑤ 样式折回：`HighlightWire.kt::composeWinner` / `HighlightWire.kt::channelFallback`
   — 生效档层为基底，其余层只补粗斜 / 下划线 / 划线 / 包围等装饰通道；计算器拒绝时回退既有
     通道归并口径，不引入默认色 / 默认档。
⑥ 绘制落槽：`app/src/main/java/io/legado/app/ui/book/read/page/entities/TextLine.kt::drawHighlightFills`
   → `app/src/main/java/io/legado/app/ui/book/read/page/HighlightDraw.kt::drawFillRun`；
   文本与装饰走 `entities/column/TextColumn.kt::draw`；预览件
   `app/src/main/java/io/legado/app/ui/book/read/HighlightFillPreviewDrawable.kt::draw`。

## 现状链路与缺口（接线前实测）

- 区间来源：`app/src/main/java/io/legado/app/model/ReadBook.kt::highlightRangesOfChapter`（ReadBook.kt:413）
  汇总规则匹配与手动锚点为章节相对半开区间；`ReadBook.kt::upHighlightSpacing`（ReadBook.kt:447）
  把守排版稳定门，间距未稳时本页跳过高亮落样。
- 旧渲染链路：`ContentTextView.upHighlight()`（ContentTextView.kt:1042）按页计算 `pageBase / pageEnd`，
  `chapterRanges.filter { it.start < pageEnd && it.end > pageBase }` 单页裁剪，再由
  `HighlightMatcher.resolve(pageBase, lineSpecs, ranges)` 落到列；填充由
  `TextLine.drawHighlightFills` 归并同几何邻列后交 `HighlightDraw.drawFillRun`。
- 缺口一（跨页拼接）：各页各自裁剪各自裁决，一条跨页高亮被切成多片后，连续性 / 缺页从未核对，
  合并全文从未重建；`CrossPageHighlightMerger`、`CrossPageOffsetResolver` 等 38 件无阅读页调用方。
- 缺口二（叠加混色）：同列多区间仅按通道逐字段覆盖（后非零通道压前通道），无乘性不透明度叠合、
  无生效档归并；`HighlightBlendCalculator` 无调用方。
- 缺口三（空白 / 空态）：`page.lines.isEmpty() || page.isMsgPage` 直接跳过，不产生片段记录；
  合并器空集入口显式拒绝 `EMPTY_FRAGMENTS`，不按空串兜底。

## 闭环链路

阅读页开页 → 段落布局 → 高亮区间计算 → 跨页合并 → 混色 → 画到 Drawable，逐跳 文件::符号：

1. 阅读页开页：`app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt::setContent`
   — `this.textPage = textPage` 后 `upHighlight()`；翻页 / 章节刷新经 `ReadView` / `PageDelegate` 回槽本视图。
2. 段落布局：`app/src/main/java/io/legado/app/ui/book/read/page/provider/TextChapterLayout.kt::TextChapterLayout`
   — 章节排版出 `TextChapter` / `TextPage` / `TextLine` / `TextColumn`；列偏移、段尾与标题标记落在
     `entities/TextLine.kt`、`entities/column/TextColumn.kt`。
3. 高亮区间计算：`ContentTextView.kt::upHighlight` → `HighlightMatcher.kt::resolve`
   — 被替换的旧逻辑：原 `HighlightMatcher.kt` 列内循环逐区间 `HighlightStyle.merge(style, range.style)`；
     现收集命中清单后交 `HighlightWire.resolveColumn(hits)`，单命中原样归一，零命中 null。
4. 跨页合并：`ContentTextView.kt::reconcileWindowSlices` → `HighlightWire.kt::reconcile` →
   `CrossPageHighlightMerger.kt::merge`
   — 切片 `PageSlice(page, start, end, text)` 归一为 `HighlightPageFragment`；定序 → 跨度核对 →
     连续性核对 → 首尾直拼；缺页落 `HasGap`，非法入参落 `Rejected`，三态挂在视图侧
     `crossPageHighlightState()` 供批注 / 摘录路径读取。
5. 混色：`HighlightWire.kt::resolveColumn` → `HighlightWire.kt::blend` →
   `HighlightBlendCalculator.kt::blend`
   — 图层 `BlendLayer(tierKey, opacity)`；档位缺省落最低档 `text-tertiary`，不透明度缺省取 fill /
     textColor 的 ARGB alpha；`Composite` / `Saturated` 取生效档层合成基底，`Rejected` 通道回退。
6. 画到 Drawable：`entities/TextLine.kt::drawHighlightFills` → `HighlightDraw.kt::drawFillRun`
   — 同填充几何邻列归并一段，按 RECTANGLE / ROUNDED / MARKER / PILL 等形状落画笔；文本色 / 粗斜 /
     装饰线由 `entities/column/TextColumn.kt::draw` 经 `HighlightDraw.obtainTextPaint` / `drawEmphasis`
     画出；样式预览走 `HighlightFillPreviewDrawable.kt::draw`。

## 接线清单

- 新增：`app/src/main/java/io/legado/app/help/HighlightWire.kt`（纯 Kotlin，零平台依赖）；
  `app/src/test/java/io/legado/app/help/HighlightWireTest.kt`（纯 JVM JUnit4，9 例）。
- 改动：`app/src/main/java/io/legado/app/help/HighlightMatcher.kt`（Range 增 `tierKey` / `opacity`
  可选字段；列裁决改走 Wire）；`app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt`
  （窗口切片收集、分组跨页合并、终态保留；未重构分页）。
- 测试覆盖：跨页边界（首页尾 + 次页首直拼）、单页（span=1）、空白页（空集拒绝）、缺口页（HasGap
  列出缺页）、重叠高亮（生效档基底 + 装饰通道合并）、混色叠加（两层 0.5 → 合成 0.75）、饱和叠合、
  拒绝回退、零命中 null。
- lint-unit 实跑：纯 JVM 件 3 个（Wire main / Matcher main / WireTest）逐项括号配平、尾逗号、
  超长、花括号全干净，`core 纯净：2 个 main 文件无平台依赖`，末行
  `LINT-UNIT: PASS（3 文件 · FAIL 0 · WARN 1）`（行预算 WARN：有效 255 行低于 1000 档，只报不拦）。
  另把界面层薄接线 `ContentTextView.kt` 一并探针复跑：结构闸（括号 / 尾逗号 / 超长 / 花括号）干净；
  「core 纯净」FAIL 仅命中其既有 android. 导入，行预算 FAIL 由其既有 1811 有效行抬高——两项均为
  界面层基线属性（与 W898 同口径：纯度闸面向 core 纯内核，不拦 app 界面层），本批未新引平台依赖、
  未改既有排版 bulk。

未验证: 编译+单测+真机翻页效果，待云端 CI。
