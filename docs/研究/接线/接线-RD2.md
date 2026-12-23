# 接线 RD2：阅读页引擎真实输出入帧 · 注入缝落地 · 引擎数据 → Compose 贴形帧

## 概览

- 开工锚定：`git rev-parse main` 实测 = `3e926d03057c61de779642ef4efdb5fda18cdc83`（派单锚点 `23212925c` 为其祖先，main 在开工后并入 MP 军图批次）；本批父提交即该 main 头，单树单父提交。
- 交付引用：`refs/heads/integ/RD2`（父提交 `3e926d03057c61de779642ef4efdb5fda18cdc83`，单父；提交哈希以 `update-ref` 结果为准）。
- 收口对象（RD2 树内相对 main 的差异面，只含下列路径）：
  - `app/src/main/java/io/legado/app/ui/book/read/page/entities/TextPage.kt`（构造期文案注入缝，算法零改动）
  - `app/src/main/java/io/legado/app/ui/book/read/page/provider/TextPageFactory.kt`（构造期文案 / 提示语注入缝，算法零改动）
  - `screenshot/build.gradle`（`:core` 纯 JVM 排版内核编译期依赖）
  - `screenshot/src/test/java/io/legado/app/ci/screenshot/ReaderEngineFixtures.kt`（引擎合成计划 → 纯数据快照模型 + 分页完整性自检）
  - `screenshot/src/test/java/io/legado/app/ci/screenshot/ReaderEngineSurface.kt`（引擎坐标 Compose 贴形组合体）
  - `screenshot/src/test/java/io/legado/app/ci/screenshot/ReaderEngineSnapshotPartA.kt`（首页 / 中页 / 章末页三帧）
  - `docs/研究/接线/接线-RD2.md`（本回执）
- 结论先行：
  - 选定 **A 路线（引擎输出 → 纯数据 → Compose 渲染）**：排版内核（`:core` 纯 JVM `LayoutComposer`）的合成计划（逐页 / 逐行 / 逐字几何）投影成纯数据模型，Compose 按引擎坐标贴字形。帧上的分页页序、行落点、行高、字 x 全部来自内核真实计算；字形由 Compose 近似绘制。
  - 旧引擎 `TextPage / ChapterProvider / ContentTextView` 在 Paparazzi 环境**仍不可直接构造出帧**（证据见第二节 B 路裁决），本批未改动 `page/entities`、`page/provider`、`page/api`、`page/delegate`、`vertical/` 任何算法函数。
  - C 路线（结构自检帧）作为保留层并入 A 路线：每帧先跑分页完整性断言（页数 ≥ 3、逐行拼接与原文一字不差、页锚点单调不回退、末页锚点覆盖原文末尾、内核未降级），断言不过帧不出。

## 一、三方案对比与选定理由

### 1.1 三条路裁决口径

判定基准：哪条路能让「阅读页视觉验收」真正成立——即帧上的分页结果是引擎真实算出的，而不是人手编的组合体；同时排版算法本体零改动。

### 1.2 B 路：layoutlib 注入（StaticLayout 中文度量）——未通，证据登记

RD1（`docs/研究/接线/接线-RD.md` §1.1–1.7）已逐点登记天然不支持项；本批复核其结论：

- 构造期碰 `appCtx` / Resources / SP / 单例：`TextPage` 两条 `getString` 默认值、`TextPageFactory` 提示语、`ReadBook.msg`、`ReadBookConfig / AppConfig` 配置读数。
- 绘制 / 度量期碰真平台链路：`ContentTextView.onDraw` 全链路、`StaticLayout` 断行 / 基线度量、`CanvasRecorder` Api29 `RenderNode` 录制、字体文件 `openFileDescriptor`、assets 字典 `char_pinyin.txt / char_dict.txt`、View 子类 `onDraw` 装配。
- Paparazzi layoutlib 不保证中文字形度量可信：`StaticLayout.getDesiredWidth` / `getLineBaseline` 在无注入字体子集的 layoutlib 下度量值不可作为验收依据；本批环境禁本地编译 / 本地跑 Paparazzi，B 路「可能通」无法在此验证，按最不可靠口径排除。
- 结论：B 路需要同时打通构造缝、度量缝、录制缝、字体缝四层，且度量可信度无法验收；不作为本批路径。留作后续若 layoutlib 注入 CJK 字体子集后再评估。

### 1.3 C 路：引擎自检帧（结构 dump + 示意矩形）——保留为断言层，不单独出帧

- 形态：把一页排版结果 dump 成可校验结构（行数、每行文字、行宽、分页位置），再渲染成「排版示意帧」（矩形框 + 文字）。
- 裁决：C 路能证明分页正确性，但视觉信息量低；单独走 C 路达不到「每个像素都好看」的观感验收。本批把 C 路的结构校验并入 A 路线每帧的前置断言（`ReaderEngineFixtures.checkIntegrity`），作为分页正确性的机械回源依据，而不是只靠人眼比对。

### 1.4 A 路：引擎输出 → 纯数据 → Compose 渲染——选定

- 引擎侧：`:core` 模块 `io.legado.app.core.text.layout.compose.LayoutComposer` 是零 android / androidx 主源 import 的纯 JVM 排版内核（纯净度由 `data_scripts/check-core-purity.py` 机械把守）。其 `ComposeRequest → ComposeResult.plan` 输出 `RenderPlan`：逐页 `PagePlan`、逐行 `PlacedLine`（原文半开区间、顶 y、行高、逐字 `CharPlacement` 字 x / 字宽）、拉伸标记。
- 数据缝：测试侧 `ReaderEngineFixtures` 把 `RenderPlan` 投影为纯数据模型 `EngineSnapBook / EngineSnapPage / EngineSnapLine / EngineSnapChar`，不持有 `Paint / Canvas / View / Context / SP / Room / Bitmap / File`。
- 渲染侧：`ReaderEngineBody` 只按模型里的引擎坐标贴字形；不二次断行、不算行宽、不回查排版内核。
- 保真取舍（与派单口径一致）：几何是真的（分页页序、行 / 字落点、行高来自内核），绘制是近似的（Compose 字形与旧引擎 `TextPaint` 度量存在差异）；排版分页是验收核心，故 A 路在此约束下最可靠。

## 二、注入缝清单（原写法 → 新写法 → 生产怎么传 → 测试怎么传）

### 2.1 已落地缝（本批差异面内）

#### 缝 1：`TextPage` 构造期文案默认值（`page/entities/TextPage.kt`）

- 原写法：
  - `var text: String = appCtx.getString(R.string.data_loading)`
  - `var title: String = appCtx.getString(R.string.data_loading)`
  - 构造期直接读 `appCtx` Resources；纯 JVM / 无 Context 环境构造即 NPE。
- 新写法：
  - `text / title` 默认置空，补两条可注入字面量参数 `textFallback: String? = null`、`titleFallback: String? = null`；`init` 内空值回落 `appCtx.getString(R.string.data_loading)`。
  - 生产调用点（`TextPageFactory` 的 `TextPage(text = it)` / `TextPage(title = it.title)` / `TextPage()`、`TextChapterLayout` 与 `ContentTextView` 内 `TextPage()`）全部省略新参数，行为与旧默认值一致。
- 生产怎么传：省略可选参数，走 `init` 回落串（`appCtx` 兜底文案）。
- 测试怎么传：纯数据装配 / 单测直接给 `textFallback / titleFallback` 字面量，不碰 `appCtx`。
- 算法边界：仅动构造期文案槽位；`upLinesPosition()`、`format()`、`removePageAloudSpan()`、`upPageAloudSpan()`、`getPosByLineColumn()`、`draw*`、`recordIfCompleted()` 等算法 / 绘制函数体一行未动（见第三节证明）。

#### 缝 2：`TextPageFactory` 提示语 / 加载文案（`page/provider/TextPageFactory.kt`）

- 原写法：
  - `private val keepSwipeTip = appCtx.getString(R.string.keep_swipe_tip)`
  - `message` 取值 `if (isRefreshingResources) appCtx.getString(R.string.data_loading) else ReadBook.msg`
- 新写法：构造形参补 `keepSwipeTip: String = appCtx.getString(R.string.keep_swipe_tip)`、`loadingText: String = appCtx.getString(R.string.data_loading)`；`message` 回落 `loadingText`。
- 生产怎么传：两处既有构造点（`ReadView.kt: TextPageFactory(this)`、`InkReadActivity.kt: TextPageFactory(ReadBookTextDataSource { ... })`）省略新参数，默认值解析 `appCtx` 串。
- 测试怎么传：装配方直传字面量提示语 / 加载文案。
- 算法边界：仅动构造期文案槽位；`hasPrev / hasNext / hasNextPlus`、`moveToFirst / Last / Next / Prev`、`curPage / nextPage / prevPage / nextPlusPage` 的取章 / 翻页判定逻辑一行未动。

#### 缝 3：`:core` 编译期依赖（`screenshot/build.gradle`）

- 原写法：`:screenshot` 只 `implementation(project(":app"))`；`TextPage` 链路不可构造，截图帧消费不到内核合成计划。
- 新写法：补 `implementation(project(":core"))`，引擎快照帧直接消费 `RenderPlan` 纯数据。
- 生产怎么传：`:core` 主源零平台 import，`:app` 既有的 `CoreEngineBridge / EnginePageBreaker` 桥接链不受影响。
- 测试怎么传：截图测试源码直接引用 `LayoutComposer / ComposeRequest / PagePlan / PlacedLine` 等纯类型。

### 2.2 已存在缝（本批不改，登记口径）

#### 缝 4：内核纯值对象请求 / 计划（`:core`）

- 形态：`ComposeRequest`（原文、章节归属、`TextStyle`、`PageSpec`）、`RenderPlan / PagePlan / PlacedLine / CharPlacement` 全为不可变纯值对象，不读视口、不查资产、不存运行态。
- 生产怎么传：`CoreEngineBridge.tryComposeHorizontal` 用已持有 `TextPaint` 实测宽灌入，行内几何交引擎 `Justifier` 分配。
- 测试怎么传：测试侧直传字面量字号 / 行距 / 缩进 / 对齐 / 版面尺寸，合成计划直接投影快照模型。

#### 缝 5：`DataSource` 接口抽象（`page/api/DataSource.kt`）

- 形态：章 / 页 / 滚动态经接口暴露，生产适配桥 `ReadBookTextDataSource` 只读映射 `ReadBook`。
- 状态：接口缝已存在；本批未改。测试侧不构造旧引擎 `DataSource`，帧数据直接来自内核计划。

### 2.3 登记未落地缝（冻结面 / 不可注入，后续批次按需评估）

| 缝位 | 卡点 | 本批处置 |
| --- | --- | --- |
| `TextPage.recordPadding`（companion `maxOf(21, 10.dpToPx())`） | companion 初始化期读密度；属录制 / 装饰溢出预算，与录制链路绑定 | 未落地；算法无关，随录制缝后续批次评估 |
| `TextPage.paddingTop = ChapterProvider.paddingTop` | 构造期读全局 provider 几何；`paddingTop` 本身是 `var` 可运行期覆写 | 未改；几何参数注入待 provider 纯数据装配入口落地后再接 |
| `ChapterProvider` 几何 / 四枚 `TextPaint` / `Typeface` | object 全局；画笔对象是平台类型，`getTypeface()` 走文件打开 | 不可注入到 JVM 纯算；未落地 |
| `TextLine` 颜色 / 下划线 / 朗读标记槽位 | 读 `ReadBookConfig / AppConfig` SP，绘制期走 Canvas | SP 槽位理论可注入；绘制函数体冻结，未落地 |
| `ContentTextView` 自绘 View / 竖排 `vertical/*` | View 子类 onDraw、竖排列宽 / 注音槽、assets 字典 | Paparazzi 天然不支持；未落地 |

## 三、排版算法零改动证明

### 3.1 差异面清单（RD2 树 vs main `3e926d030`）

- 修改：
  - `app/src/main/java/io/legado/app/ui/book/read/page/entities/TextPage.kt`
  - `app/src/main/java/io/legado/app/ui/book/read/page/provider/TextPageFactory.kt`
  - `screenshot/build.gradle`
- 新增：
  - `screenshot/src/test/java/io/legado/app/ci/screenshot/ReaderEngineFixtures.kt`
  - `screenshot/src/test/java/io/legado/app/ci/screenshot/ReaderEngineSurface.kt`
  - `screenshot/src/test/java/io/legado/app/ci/screenshot/ReaderEngineSnapshotPartA.kt`
  - `docs/研究/接线/接线-RD2.md`

### 3.2 算法函数逐项比对

- `TextPage.kt`：RD2 Blob 由 main 版 + 构造缝合成（`git show main:…/TextPage.kt` 导出后仅改构造形参与 `init`）；`git diff main <staging>` 仅见构造区与 `init` 块，下列算法函数体逐行未变：
  - `upLinesPosition()`（底部对齐行位置回摆）
  - `format()`（消息页静态排版分支）
  - `removePageAloudSpan()` / `upPageAloudSpan()`（朗读标志）
  - `getPosByLineColumn()`（行 / 列 → 章节位置）
  - `draw()` / `drawPage()` / `recordIfCompleted()`（录制上屏链路）
  - `upRenderHeight()` / `hasImageOrEmpty()` / `invalidate()` 等
- `TextPageFactory.kt`：diff 仅构造形参与 `message` 取值；`hasPrev / hasNext / hasNextPlus`、`moveToFirst / Last / Next / Prev`、`curPage / nextPage / prevPage / nextPlusPage` 函数体未变。
- 冻结目录零触碰：`page/provider/*`（除 `TextPageFactory.kt` 构造缝）、`page/entities/*`（除 `TextPage.kt` 构造缝）、`page/api/*`、`page/delegate/*`、`vertical/*` 在 RD2 树内保持 main 版本。
- 测试侧不引用 `TextPage / TextChapter / TextChapterLayout / ChapterProvider / VerticalPaginator`；目录消歧等旧链路本批未接。
- 主源 :app 改动仅限上述两件实体 / 工厂的构造缝；未改任何 SP 读数、配置默认值、断行 / 行高 / 分页算法。

### 3.3 并行批次未并入项声明

工作区另有并行批次遗留的未提交改动（`ContentTextView.kt`、`PageView.kt`、`ReadView.kt`、`delegate/*`、`column/*`、`ChapterNoteBridge / ChapterPlanBridge / CoreEngineBridge / CoreLineGeometry / DualColumnBridge / EnginePageBreaker / Epub* / PlaceholderBandColumn / TextChapterLayout / ZhLayout`、`vertical/*` 等）。RD2 单树索引只显式添加本批收口路径，上述文件在 RD2 树内保持 main 版本，未并入。

## 四、帧保真度说明（哪些是真的、哪些是近似）

### 4.1 三帧（`ReaderEngineSnapshotPartA.kt`）

- `engineFirstPage()`：正文第一页。页眉章名 / 书名、头部时间电量、段首缩进、首行起排来自内核首页计划。
- `engineMiddlePage()`：章节中间页。跨页分页结果——页界不掉字、页锚点单调、中间页落在首末页之间——来自内核分页器；页序与行归属为真实输出。
- `engineChapterEndPage()`：章末页。页尾处理、末页锚点覆盖原文末尾来自内核计划。

### 4.2 真实项（引擎计算）

- 分页页序：哪些行落在哪一页、总页数，由内核 `Paginator` 按行高 / 行距 / 页眉页脚带分账。
- 行断点：每行文字片段与原文半开区间，由 `LineBreaker` 断行 + `Justifier` 对齐产出。
- 行 / 字几何：行顶 y、行高、首字 x、逐字 x / 字宽（含两端对齐拉伸量分配），随 `PlacedLine / CharPlacement` 投影。
- 覆盖校验：逐行拼接与去换行原文一字不差；页锚点单调闭合；末页锚点覆盖末尾；内核未降级。

### 4.3 近似项（Compose 绘制）

- 字形度量：Compose `BasicText` 按自身字体度量排一行文本；内核字宽分档（全角 / 半角 / 压缩）与 Compose 实际 advance 可能有偏差，行内字距为近似。
- 字体：正文取 `InkFonts.composeFamily`  Compose 族；旧引擎 `Typeface` 注入文件 / 字体回退链未接入，字形非同一套字体文件。
- 行高：组合层按 16sp 字号 × 1.8 倍行距（28.8dp）贴形；内核行高（字号 + 行距格值）作为定位基准，视觉行高为近似折算。
- 装饰态：朗读 / 搜索高亮、下划线、评论标记列、竖排列布局、翻角阴影、骨架光带等本批不入帧。

### 4.4 保真度口径

- 分页正确性：可机械回源（`checkIntegrity` 断言 + 锚点区间），帧上可见。
- 观感一致性：与生产旧引擎自绘帧存在字宽 / 字体 / 行高近似差；验收以分页结构 + 版面骨架为准，字形级像素对齐留待字体子集注入后的引擎帧批次。

## 五、缺口台账

- G1：旧引擎自绘正文帧仍拍不出。卡点：构造缝之外的绘制 / 录制 / 字体 / assets 链路未打通（见 2.3 未落地缝）。后续：先落 provider 纯数据装配入口，再评估 layoutlib 注入 CJK 字体子集后挂 `AndroidView` 引擎帧。
- G2：竖排列布局 / 注音小字列 / 竖排标题未入帧。卡点：`vertical/*` 引擎自绘 View 与列宽参数（列宽 0.82、左 18% 注音槽）未进快照模型；本批内核 `Orientation.VERTICAL` 分支未出帧。
- G3：标题段 / 夹注行 / 图片列的混排几何未入帧；内核浮位图占位 / 脚注计划在本批样例未触发。
- G4：空章 / 排版失败 / 无书 / 无章四态、骨架屏条与光带未出帧；夜读墨黑 / 青灯石青 / 宣纸旧黄预设未参数化遍历。
- G5：Compose 字形与旧引擎 `TextPaint` 度量差未收口；字族五角色绑定（正文 / 标题 / 注音 / 数字 / 等宽）待整机帧批次核查。
- G6：对照阅读选择器、人物足迹、生字本、竖排 PDF 导出、字体设置实时预览等规格条目无对应实现，归产品 / 后续批次。

## 六、纪律自证

- 未跑 `gradlew / gradle / javac / kotlinc`，编译只走云端 CI；本批代码签名逐项对齐主源既有公开接口，未本地编译验证。
- 未 `checkout / worktree / merge / reset / rm`；`rm -f` 仅按口径清理临时索引文件 `idx-RD2` 与其 lock。
- 未动 `refs/heads/main`，未 `push`；`integ/RD2` 由 `commit-tree` 单父提交后 `update-ref` 建立。
- 未改任何既有测试断言值、未加 `@Ignore`、未删既有测试；新增三帧为独立测试方法，不修改既有快照基线文件。
- 未改 `settings.gradle`；`screenshot/build.gradle` 仅补 `:core` 编译期依赖，未动既有 Compose / Paparazzi 配置。
- 排版引擎算法（分章、分页、断行、行高计算、标点挤压、悬挂缩进、竖排列宽）一行未改；平台缝位中落地的两件均为构造期文案槽位，生产省略即回落 `appCtx` 原行为，无双轨路径、无 `if (isTest)` 分支。
- 并行批次遗留的其他未提交 / 未跟踪件未纳入本批索引，`update-index` 只显式添加本批收口路径。
