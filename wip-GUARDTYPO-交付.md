# wip/GUARDTYPO 交付报告 · 阅读页竖排视觉参数防回归守卫

- 基线：wip/WAVEBASE，工作树 HEAD 起点 43ebc9abd8c7e6710a385e81419e880786f89b12，分支 wip/GUARDTYPO。
- 本单范围：只新增守卫测试与本报告；未改任何产品代码数值；未删既有测试。
- 编译：按 R1 禁本地编译，未跑 gradlew/gradle/javac/kotlinc；测试「是否通过」状态为未执行（待云端 CI）。

## 一、规格逐字引用（原文未改写）

### 切片-09-阅读页竖排.md:7（3.1~3.3 整段逐字）

> 三、阅读页3.1 正文排版竖排：列宽 = 屏幕宽 × 0.82，左侧 18% 留给注音/批注小字字号：18sp，行距 = 字号 × 1.8，列间距 = 字号 × 2.5字体：正文 Noto Serif SC（思源宋体），注音小字无衬线 10sp章节标题：右侧竖排，比正文大 2sp 加粗，与正文间距 24dp阅读进度：页面最右边缘一条竖线 1dp 宽，已读 = 朱砂色，未读 = 云灰色3.2 底色与光影纸张底 #F7F1E6，叠加 2px noise texture 宣纸颗粒左上角暖光渐变（模拟烛光 2800K），左上方微暖微亮，右下角略暗章节氛围层：读《城濮之战》→ 远处极淡水墨战场轮廓粒子，不是图是粒子勾勒3.3 翻页不是左右滑，是纸面从右下角掀起一个角，整页像真实纸张翻过去（400ms）翻页中可见纸张背面墨色透印（texture alpha 15%）翻角有真实物理阴影3.4 卷轴模式（可选）正文变成横向长卷，手指横划 = 画卷滚动展开。两侧边缘有卷轴木质纹理。

### 切片-09-阅读页竖排.md:12（总纲复核）

> 保留 Legado 文本解析/分章/分页/翻页。竖排正文 18sp、行距 1.8x、列间距 2.5x、Noto Serif SC。

### 切片-09-阅读页竖排.md:24（对照书双列，无数值）

> 点一下 → 阅读页从单列裂成左右双列竖排。左列是原书（墨色正文），右列是对照书（石青色正文）。两列独立滚动——左列翻左、右列翻右，各翻各的。

### 切片-09-阅读页竖排.md:29（测量缓存，行为项）

> 竖排文字测量 | 首次分页后把每列每字的 x/y 缓存到 sparse array | 重排速度 ×3

### 其他切片交叉锚点

- 切片-03-设计token与四层框架.md:101：`| 材质 | gradient mesh 左上暖光渐变（烛光 2800K）、noise texture 宣纸颗粒全覆盖、页边朱砂竖线 subtle border |`
- 切片-03-设计token与四层框架.md:102：`| 动效 | 翻页 parallax 掀角 400ms（背面墨透 15%）、气泡 spring 弹入 250ms、字面墨爆 100ms 冲击波 |`
- 切片-03-设计token与四层框架.md:225：`| 注音小字 | Noto Sans SC Light 10sp | woff2 | 延迟加载 |`
- 切片-03-设计token与四层框架.md:259：`--bg-page: #F7F1E6; /* 阅读页纸白 */`
- 切片-14-字体系统.md:7：`正文（宋体）Noto Serif SC … 标题思源宋体 SemiBold … 注音小字 Noto Sans SC Light 10sp 延迟加载 …`
- 切片-15-全局动效铁律.md:7：`翻页掀角400ms cubic-bezier(0.4,0,0.2,1)`

## 二、参数对照表（规格值 / 实现 file:line / 结论）

实现单源：`app/src/main/java/io/legado/app/ui/components/VerticalReaderParams.kt`；
转发层：`app/src/main/java/io/legado/app/ui/book/read/vertical/VerticalTokens.kt`；
调色板：`app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt`；
字体契约：`app/src/main/java/io/legado/app/ui/font/FontRole.kt`。

1. 列宽比例 0.82（切片-09:7「列宽 = 屏幕宽 × 0.82」）
   - 实现：VerticalReaderParams.kt:32 `COLUMN_WIDTH_RATIO: Double = 0.82`。
   - 结论：一致。
2. 左侧注音/批注栏 18%（切片-09:7「左侧 18% 留给注音/批注小字」）
   - 实现：VerticalTokens.kt:43 `NOTE_BAND_RATIO = 1.0 - COLUMN_WIDTH_RATIO`，派生值 0.18，不另立系数。
   - 结论：一致（派生口径，测试同时断言派生关系）。
3. 正文字号 18sp（切片-09:7「字号：18sp」；切片-09:12「竖排正文 18sp」）
   - 引擎 token：VerticalReaderParams.kt:35 `BODY_FONT_SIZE_SP = 18.0`。
   - 结论：token 一致；壳层接线存在偏差，见偏差条目 D1。
4. 行距系数 1.8（切片-09:7「行距 = 字号 × 1.8」；切片-09:12「行距 1.8x」）
   - 实现：VerticalReaderParams.kt:38 `LINE_HEIGHT_RATIO = 1.8`。
   - 结论：一致。
5. 列间距系数 2.5（切片-09:7「列间距 = 字号 × 2.5」；切片-09:12「列间距 2.5x」）
   - 实现：VerticalReaderParams.kt:41 `COLUMN_GAP_RATIO = 2.5`。
   - 结论：一致。
6. 注音小字字号 10sp（切片-09:7「注音小字无衬线 10sp」；切片-03:225、切片-14:7「Noto Sans SC Light 10sp」）
   - 实现：VerticalReaderParams.kt:44 `ANNOTATION_FONT_SIZE_SP = 10.0`；FontRole.kt:106 `sizeSp = LABEL_SANS_SIZE`，FontRole.kt:147 `LABEL_SANS_SIZE_SP = 10`。
   - 结论：一致。
7. 章节标题字号增量 +2sp（切片-09:7「比正文大 2sp 加粗」）
   - 实现：VerticalReaderParams.kt:47 `TITLE_FONT_SIZE_DELTA_SP = 2.0`。
   - 结论：一致。
8. 标题与正文间距 24dp（切片-09:7「与正文间距 24dp」）
   - 实现：VerticalReaderParams.kt:50 `TITLE_BODY_GAP_DP = 24.0`。
   - 结论：一致。
9. 进度线宽 1dp（切片-09:7「一条竖线 1dp 宽」）
   - 实现：VerticalReaderParams.kt:53 `PROGRESS_LINE_WIDTH_DP = 1.0`；渲染取用 VerticalPageView.kt:527。
   - 结论：一致。
10. 已读段朱砂色（切片-09:7「已读 = 朱砂色」）
    - 实现：VerticalReaderParams.kt:59 `progressLineColor = ComponentPalette.TEXT_ACCENT`；ComponentPalette.kt:37 `TEXT_ACCENT = 0xFFC23B2E`；渲染 VerticalPageView.kt:535-537。
    - 结论：一致。
11. 未读段云灰色（切片-09:7「未读 = 云灰色」）
    - 实现：ComponentPalette.kt:34 `TEXT_TERTIARY = 0xFF9B9687`；渲染 VerticalPageView.kt:531-533。
    - 结论：一致。
12. 纸张底 #F7F1E6（切片-09:7「纸张底 #F7F1E6」；切片-03:259）
    - 实现：ComponentPalette.kt:19 `BG_PAGE = 0xFFF7F1E6`。
    - 结论：一致。
13. 宣纸噪点 2px 级颗粒（切片-09:7「叠加 2px noise texture」；切片-03:101）
    - 实现：InkTokens.kt:167 `NOISE_GRID_DP = 2f`；取用 VerticalPageView.kt:396（grid 经 dp→px，颗粒 2px 见方）。
    - 结论：数值一致；常量位于 Compose 薄封装层，纯数值层无同名 token，见分层记录 S1。
14. 翻页掀角时长 400ms（切片-09:7「（400ms）」；切片-03:102；切片-15:7）
    - 实现：VerticalTokens.kt:58 `PAGE_PEEK_DURATION_MS = 400`；InkTokens 转发 `DURATION_PEEL`。
    - 结论：一致。
15. 背面墨色透印 alpha 15%（切片-09:7「texture alpha 15%」；切片-03:102「背面墨透 15%」）
    - 实现：VerticalTokens.kt:61 `BACK_INK_ALPHA = 0.15f`；取用 VerticalPageView.kt:555-557。
    - 结论：一致。
16. 掀角缓动曲线 cubic-bezier(0.4, 0, 0.2, 1)（切片-15:7）
    - 实现：ComponentPalette.kt:171 `PAGE_TURN_EASING = [0.4f, 0f, 0.2f, 1f]`。
    - 结论：一致。
17. 正文字体 Noto Serif SC / 标题 SemiBold / 注音 Noto Sans SC Light（切片-09:7、切片-03:225、切片-14:7）
    - 实现：FontRole.kt:70 BODY_SERIF 候选 NotoSerifSC-Regular（:74-75）；FontRole.kt:84 TITLE_SERIF 候选 NotoSerifSC-SemiBold（:88-89）；FontRole.kt:98 LABEL_SANS 候选 NotoSansSC-Light（:102-103）。
    - 结论：一致（候选资产名契约；真实字体文件命中与否由字体注册表兜底，不在本守卫范围）。
18. 派生度量：屏宽 1080dp → 栏宽 885.6；字号 18sp → 行高 32.4、列间距 45.0
    - 实现：components/VerticalReaderParams.kt `computeVerticalColumnMetrics`（columnWidthDp = 宽×0.82；lineHeightSp = 字号×1.8；columnGapSp = 字号×2.5）。
    - 结论：一致。

## 三、守卫测试清单

新增文件：`app/src/test/java/io/legado/app/ui2/reading/VerticalLayoutGuardTest.kt`（包 `io.legado.app.ui2.reading`，JUnit4，纯 JVM 可加载；被测的 InkTokens 为 Compose 薄封装，与既有 InkTokensTest 同口径，测试内不构造 View/Context）。

测试方法与断言要点：

1. `版心宽度比例 0点82 与左侧注音栏 18%`
   - 断言 COLUMN_WIDTH_RATIO == 0.82；NOTE_BAND_RATIO == 0.18f；NOTE_BAND_RATIO == 1 − COLUMN_WIDTH_RATIO（防第三套系数）。
2. `正文与注音字号对齐规格`
   - BODY_FONT_SIZE_SP == 18.0；ANNOTATION_FONT_SIZE_SP == 10.0。
3. `行距系数 1点8 列间距系数 2点5`
   - LINE_HEIGHT_RATIO == 1.8；COLUMN_GAP_RATIO == 2.5。
4. `章节标题增量 2sp 与标题正文间距 24dp`
   - TITLE_FONT_SIZE_DELTA_SP == 2.0；TITLE_BODY_GAP_DP == 24.0。
5. `右缘进度线宽 1dp 且已读段取朱砂单源`
   - PROGRESS_LINE_WIDTH_DP == 1.0；progressLineColor == TEXT_ACCENT。
6. `宣纸底色与云灰未读段对齐规格色值`
   - BG_PAGE == 0xFFF7F1E6；TEXT_TERTIARY == 0xFF9B9687；TEXT_ACCENT == 0xFFC23B2E。
7. `宣纸噪点颗粒粒度 2px 级`
   - InkTokens.NOISE_GRID_DP == 2f。
8. `掀角翻页时长 400ms 背面墨透 15%`
   - PAGE_PEEK_DURATION_MS == 400；BACK_INK_ALPHA == 0.15f。
9. `掀角缓动曲线 cubic-bezier 0点4 0 0点2 1`
   - PAGE_TURN_EASING 数组逐元素等于 [0.4, 0, 0.2, 1]。
10. `正文宋体 注音无衬线 Light 标题 SemiBold 候选就位`
    - BODY_SERIF 候选含 NotoSerifSC-Regular；LABEL_SANS 候选含 NotoSansSC-Light；LABEL_SANS.sizeSp == 10；TITLE_SERIF 候选含 NotoSerifSC-SemiBold。
11. `派生度量 1080dp 栏宽 885点6 行高 32点4 列间距 45`
    - computeVerticalColumnMetrics(1080.0, 18.0) 的 columnWidthDp / lineHeightSp / columnGapSp 分别 885.6 / 32.4 / 45.0。

合计：11 个测试方法，25 条断言。每条断言右侧规格值均在行末注释标注切片名:行号与原句摘录；左侧全部直引实现常量，无无来源字面量副本。

### 既有守卫登记（本单未重复删除，并存）

- `app/src/test/java/io/legado/app/ui/components/VerticalReaderParamsTest.kt`：0.82 / 18 / 1.8 / 2.5 / 10 / 2 / 24 / 1.0、进度线朱砂色、派生 885.6 / 32.4 / 45。
- `app/src/test/java/io/legado/app/ui/book/read/vertical/VerticalLayoutSpecTest.kt`：token 比例、版心几何、列内 pitch / 列间距。
- `app/src/test/java/io/legado/app/ui/book/read/ink/InkTokensTest.kt`：12 色、DURATION_PEEL=400、BACK_TRANSMISSION_ALPHA=0.15、InkSpec 排版常量。
- `app/src/test/java/io/legado/app/ui/components/ComponentPaletteTest.kt` / `DesignTokenGuardTest.kt`：BG_PAGE / TEXT_TERTIARY / TEXT_ACCENT / PAGE_TURN_EASING。

## 四、偏差与缺实现条目

### 偏差（token 值一致，壳层接线偏离规格；未改产品代码，留人裁）

D1. 竖排实际正文字号壳层接线走 legacy 配置默认 20sp，规格为 18sp。
- 规格：切片-09:7「字号：18sp」；切片-09:12「竖排正文 18sp」。
- token 层：VerticalReaderParams.kt:35 BODY_FONT_SIZE_SP = 18.0；工厂默认 `bodySp = VerticalTokens.BODY_SP`（AndroidVerticalFactory.kt:46）。
- 偏离点：InkReadController.kt:491 `val bodySp = ReadBookConfig.textSize.coerceAtLeast(1).toFloat()`；legacy 默认 ReadBookConfig.kt:945 `textSize: Int = 20`；快照默认 InkTypesetParams.kt:75 `textSizeSp = 20`。即用户未自定义字号时，竖排渲染取 legacy 20sp，而非规格 18sp。
- 建议（仅记录，未动手）：竖排模式下以 VerticalReaderParams.BODY_FONT_SIZE_SP 为默认，用户自定义字号作为可选覆盖；是否保留 legacy 20sp 兜底交产品裁。

### 缺实现（规格有写、源码无对应数值/模式，不编造断言）

M1. 烛光 2800K 色温数值无常量。
- 规格：切片-09:7「左上角暖光渐变（模拟烛光 2800K）」；切片-03:101「烛光 2800K」。
- 现状：源码无 Kelvin 色温常量（grep 2800 / kelvin 仅命中注释）；暖光以 warmth 0f..1f 斜坡实现（help/candlelight/CandlelightModel.kt:19-23 DEFAULT_WARMTH=0.5），CandlelightOverlay.kt:87-89 走金铜两站色温插值，不自拟色温 hex。
- 结论：暖色叠层已实现；「2800K」这一数值口径无守卫目标，记缺实现。建议后续在 components 纯数值层立 `CANDLELIGHT_COLOR_TEMP_K = 2800` token，渲染层色温映射到该锚点。

M2. 卷轴模式（§3.4 横向长卷）未实现。
- 规格：切片-09:7「3.4 卷轴模式（可选）正文变成横向长卷，手指横划 = 画卷滚动展开。两侧边缘有卷轴木质纹理。」
- 现状：ReaderLayoutMode.kt:21-28 仅 Vertical / Horizontal 两种分页方向；全仓未检索到卷轴连续滚动模式或卷轴木质纹理实现。
- 结论：缺实现；规格标注「可选」，无数值可断言，未立测试。

### 规格无数值 / 行为已实现（不立数值断言，登记在案）

B1. 对照书双列独立滚动（切片-09:24）：规格无数值；实现侧 InkCompareEntryState.kt、D20CompareEntryPanel.kt 在位，属行为实现。
B2. 竖排测量缓存 x/y sparse array（切片-09:29）：VerticalMeasureCache.kt 在位（advanceCache / rectCache 两层 HashMap，等价 sparse array）；「重排速度 ×3」为性能目标，源码无对应倍率常量，未立断言。
B3. 章节氛围粒子「粒子勾勒、不是贴图」（切片-09:7）：规格未给颗数；实现 InkTokens.PARTICLE_COUNT=28 / 低端 14 为实现收口值，不属规格守卫范围。

### 散落字面量 / 分层记录（只记录，未改代码）

S1. 噪点粒度常量在 Compose 薄封装层：InkTokens.kt:167 `NOISE_GRID_DP = 2f`，纯数值层（components / vertical）无同名 token。建议：上移为 `VerticalReaderParams.NOISE_GRID_DP`（或 components 层），InkTokens 只做转发，与其余排版参数同单源。
S2. legacy 阅读配置默认值与竖排规格口径并列：ReadBookConfig.kt:945-947 `textSize=20 / letterSpacing=0.1f / lineSpacingExtra=12`，为旧横排读者可调配置默认值；竖排引擎 bodyLineMul 默认 1f 基准。建议壳层明确「竖排规格 token 为默认、配置覆盖为可选」的优先级，避免两套默认口径长期并列。
S3. 边缘翻页手势区 1/5：VerticalTokens.kt:55 `EDGE_ZONE_RATIO = 1f/5f`；规格切片中未检索到 1/5 口径原文，属实现自定比例，本守卫未立断言。建议规格补锚点后再补守卫。

## 五、二阶 / 三阶影响分析

1. 对既有竖排实现的回归保护范围：
   - 守卫直引单源 token（VerticalReaderParams / VerticalTokens / ComponentPalette / FontRole），覆盖版心比例、字号、行距、列距、标题增量与间距、进度线宽与双色、纸底、噪点粒度、掀角时长 / 透印 alpha / 缓动曲线、字体角色候选。任一上述数值被改坏，CI 单测即红，且失败信息直接指向规格切片行号。
   - 守卫不触碰渲染管线、不改变任何运行时取值；纯读常量，对既有竖排渲染行为零侵入。
2. 对后续调参成本：
   - 规格微调（如字号改 19sp、行距改 1.75）时，先改单源 token，再按断言报错同步更新守卫期望值与注释锚点；断言注释保留切片出处，后人可回源核对，不会出现「测试期望值无来源」的漂移。
   - 派生关系断言（注音栏 = 1 − 版心比例）防止两侧比例被改成不自洽。
3. 被改坏时的报错可读性：
   - 每条断言独立成方法，失败方法名即参数名（如「行距系数 1点8 列间距系数 2点5」）；行末注释给出切片:行号与原句，验收者不必翻规格全文即可定位。
   - 字体候选用 `any { startsWith(...) }` 而非写死完整文件名，新增 otf/ttf 变体不会误红。
4. 反例与边界：
   - 规格未写死的量（页边距、粒子颗数、暗角强度、弹簧刚度）未立断言，避免把实现收口值误当规格契约。
   - 2800K、卷轴模式暂无实现，守卫不编造期望值；待实现接线后再补对应 token 与断言。
   - 测试在普通 JVM 运行，不实例化 TextPaint / View；Android 绑定层（TextPaintVerticalMetrics、工厂密度换算）仍需真机 / 仪器测试覆盖，本守卫不替代。
5. 长期维护成本：
   - 新增守卫与既有 VerticalReaderParamsTest / InkTokensTest 存在参数级重叠；代价是同一参数两处断言，收益是阅读域 consolidated 守卫自带规格锚点。后续若合并，以既有单测为收口、本件作为规格回源视图，避免长期双写漂移。
   - 字体候选名随资产文件更名会触发断言；这是有意为之——资产契约改名必须同步规格角色。

## 六、push 对账

- 提交：见交付回复中的 HEAD commit sha。
- 推送：仅执行一次 `git push origin HEAD:wip/GUARDTYPO`；推送后 `git ls-remote origin wip/GUARDTYPO` 对账结果记入下节（待 push 后回填）。
- 本地编译 / 单测：未执行（R1）。CI 绿红：待云端 CI 结果。

## 七、未闭合项

- D1 字号壳层接线偏差（legacy 20sp vs 规格 18sp）待产品 / 架构裁决，本单未改产品代码。
- M1 2800K 色温常量、M2 卷轴模式待后续实现后补守卫。
- S1/S2/S3 分层与口径建议待排期收口。
- 云端 CI 结果未出；本单测试是否全绿以 CI 为准。
