# wip/SPINE 书脊分支 · 交付报告

- 基线 HEAD：`ffaf68813bfe158f25f696ca57b2996bab05e523`（书架卡片单已合入头部）
- 本单 HEAD commit：`6ef2fe9bf9fbe7877cb2f85097b00bb2bd05e2f4`
- 分支：`wip/SPINE`（唯一一次 push，推送后远端 sha 对账一致，见末节）
- 本地编译 / 单测：**未执行**（R1 禁本地编译；编译与单测只由云端 CI 判，本报告不写“编译通过”）。CI 绿红结果待云端判定。

---

## 一、规格回源（file:line 原文逐字抄录）

### 1.1 关键词命中情况

- `grep -rn "书脊" docs/`：**无命中**（规格原文用“竖排书名卡片 / 脊背”措辞，未出现“书脊”二字）。
- 按备用词「竖排 / 22sp / 0.42 / 金点 / 朱砂竖线 / 屏高」复扫，命中如下。本单按任务给定的已确认条款实现；规格原文更严处以原文为准。

### 1.2 docs 原文命中

| 锚点 | 逐字原文 |
|---|---|
| `docs/落文-规格切片/切片-10-书架页.md:8` | `│  春秋左传                │       │  竖排书名 22sp 墨色加粗` |
| `docs/落文-规格切片/切片-10-书架页.md:22` | `└─────────────────────────────────┘每本书一张悬浮墨色卡片，阴影 = 暖金色微光溢出（0 0 12px rgba(212,165,74,0.3)），不是黑灰阴影书名竖排 22sp 加粗墨色，书名右侧一道朱砂竖线，线长 = 阅读进度比例触摸卡片：卡片微微 3D 前倾旋转 5°，阴影从暖金变为朱砂点进卡片：卡片朝你飞来放大到满屏 → 书名字散成粒子 → 正文从粒子中浮现右滑删除：卡片碎成墨滴散开卡片下方悬浮 15-20 粒极淡金色微粒，缓慢随机飘动无封面图。书名就是封面。` |
| `docs/落文-规格切片/切片-25-卡片设计规格.md:19` | `- 书名竖排 22sp 墨色 Bold；作者竖排 11sp 石青；字数竖排 10sp 云灰；云灰细线 1px 分隔；右侧朱砂进度竖线 2dp（已读朱砂/未读云灰）；右下角落文金点 6dp。` |
| `docs/落文-规格切片/切片-25-卡片设计规格.md:20` | `- 宽=屏宽×0.28，高=屏高×0.42；悬浮 `cameraDistance` 前倾 5°，点击加深到 8°；右滑删除＝碎成 8-12 粒碎墨散开 200ms；长按菜单＝置顶/导出批注/删除（竖排三行）。` |
| `docs/落文-规格切片/切片-25-卡片设计规格.md:66` | `4. 尺寸合规：书架卡 0.28×0.42、战役卡 0.85×96dp、典籍卡 0.28×160dp、专题 72dp、搜索卡 56dp、名物索引 72dp、名物条目 60-80dp、关系卡 0.45、设置行 48dp（逐条给行号）；` |
| `docs/落文-规格切片/切片-03-设计token与四层框架.md:90` | `| 组件 | Card 竖排书名+朱砂进度线、状态覆盖：默认/悬浮/点击/删除/空书架 |` |

### 1.3 源码侧既有“书脊 / Spine”命中（HEAD 基线）

- `app/src/main/java/io/legado/app/ui2/shelfpage/state/ShelfBook.kt:9,12,13,17,26,38,39,42,61`：书脊宽度下限、竖排书名、脊宽归一注释。
- `app/src/main/java/io/legado/app/ui2/shelfpage/state/ShelfEvent.kt:10,13`：点开书脊 / 长按书脊事件。
- `app/src/main/java/io/legado/app/ui2/shelfpage/state/ShelfUiState.kt:15`：书脊列表态 Content。
- `app/src/main/java/io/legado/app/ui2/shelfpage/view/ShelfScreen.kt:21,64`：Content 走横向书脊列表，`ShelfSpine(book, onClick)`。
- `app/src/main/java/io/legado/app/ui2/shelfpage/view/ShelfSpine.kt:25,29,61`：旧书脊件（本次重写）。
- `app/src/main/java/io/legado/app/ui2/shelfpage/view/ShelfStates.kt:28`：Content 由书脊列表负责，本件不落占位。
- `app/src/main/java/io/legado/app/ui2/shelfpage/skeleton/ShelfEmptyIllustration.kt:20,45`：空态两笔极淡书脊轮廓。
- `app/src/main/java/io/legado/app/ui2/shelfpage/skeleton/ShelfSkeleton.kt:24`：加载骨架一排书脊占位条。
- `app/src/main/java/io/legado/app/ui2/shelf/spine/SpineGeometry.kt / SpineGild.kt / SpineShadow.kt / SpineHighlight.kt`：既有书脊几何 / 烫金 / 双层投影 / 高光修饰符（索引内，未在本单落盘，未删改）。

### 1.4 已确认条款（本单实现口径）

1. 书架书名竖排、22sp Bold。
2. 书脊高度 = 0.42 屏高。
3. 书脊上下各一枚金点。
4. 朱砂色进度竖线沿书脊内缘按阅读进度填充（未读段云灰轨道）。
5. 点击书脊进书。

---

## 二、改动文件清单与职责

### 2.1 新增 `state/ShelfSpineTokens.kt`（token 单源，纯 JVM）

- 书脊全部字号 / 字重 / 线宽 / 高度占比 / 金点尺寸 / 色值收口到本件；渲染层与单测只引用本件，不内联 hex / dp / sp。
- 颜色真值转发既有 `ComponentPalette`：墨色 `TEXT_PRIMARY`、朱砂 `TEXT_ACCENT`、云灰 `TEXT_TERTIARY #9B9687`、暖金 `BRAND_GOLD`，未新造色值。
- 字号 / 加粗 / 线宽转发 components 层 `ShelfParams` 既有档位，不抄第二份字面量副本。
- 纯函数：`spineHeightDp(screenHeightDp)`、`progressLineDp(progress, spineHeightDp)`、`truncateTitle(title, maxChars)`。

### 2.2 新增 `state/ShelfSpineProducer.kt`（生产者 / 持久化快照 / 执行前校验）

- `RawSpineEntry`：上游未归一原始条目（id / title / author / coverSeed / progress / unread / spineWidthDp）。
- `ShelfSpineValidator`：执行前准入校验。`rawWellFormed` 判 id / 书名非空白、进度有限；`isWellFormed` 复检书名非空、进度有限、脊宽不低于下限。校验只返回布尔，不落库不改状态。
- `ShelfSpineShelf`：归一后不可变书脊列表快照，视图只读；`isEmpty` 标记空快照；`Empty` 空快照常量。
- `ShelfSpineProducer.produce(raw)`：先过滤不合规入参 → 映射 `ShelfBook`（进度 / 未读 / 脊宽归一在 ShelfBook 属性读取时完成）→ 复检兜底；原列表不改，返回新快照。空表 / 全不合规返回 `Empty`。

### 2.3 修改 `state/ShelfUiState.kt`（持久化段接线）

- 接口 `companion object` 新增 `fromSpine(shelf: ShelfSpineShelf, selectedId: String? = null)`：把生产者快照落进 `Content` 态，视图只读快照列表；空快照即空 Content，渲染层不补占位书脊。
- 既有四态契约与 `when` 穷尽分派未改。

### 2.4 重写 `view/ShelfSpine.kt`（消费者 / 渲染分支）

- 高度：`LocalConfiguration.current.screenHeightDp` → `ShelfSpineTokens.spineHeightDp`，0.42 屏高取整。
- 竖排书名：逐字 `BasicText` 堆叠，22sp、Bold、衬线、行高 token；书名经 `truncateTitle` 截断，超长末位省略号，不溢出、不重叠。
- 上下金点：`SpineGoldDot` 私有件，直径 / 暖金色取 token。
- 进度竖线：内缘（CenterEnd）云灰轨道贯穿，已读朱砂段按 `book.progress` 高度填充；线宽 token 2dp。
- 点击：`clickable(onClick)` 回调进书；`minimumInteractiveComponentSize` 把命中区保底到 48dp 触控目标。
- 脊面底色沿用当前皮肤 `paperRaised`；双层斜投影复用既有 `spineShadow`。旧版 `spineGild` 描金矩形不再调用（文件保留，未删）。

### 2.5 修改 `skeleton/ShelfPreview.kt`（预览走同一四段链）

- 三套 Content 预览改为 `ShelfUiState.fromSpine(sampleShelf())`；`sampleShelf()` 经 `ShelfSpineProducer.produce(RawSpineEntry…)` 产出，与生产路径同一生产者 / 校验 / 快照链，不再直接构造 `ShelfBook` 列表。

### 2.6 新增 `src/test/java/io/legado/app/ui2/shelfpage/ShelfSpineTokensTest.kt`（JVM 单测）

见第四节。

---

## 三、token 名与值（单源）

| token 名 | 类别 | 值 / 口径 | 出处 |
|---|---|---|---|
| `ShelfSpineTokens.TITLE_SP` | 字号 | 22.0（转发 `ShelfParams.TITLE_SP_TWO_COL`） | 切片-10:8、切片-25:19 |
| `ShelfSpineTokens.TITLE_BOLD` | 字重 | true（转发 `ShelfParams.TITLE_BOLD`） | 切片-25:19 |
| `ShelfSpineTokens.TITLE_LINE_HEIGHT_SP` | 行高 | `TITLE_SP + 2.0` | 与主卡片竖排行高同口径 |
| `ShelfSpineTokens.PROGRESS_LINE_WIDTH_DP` | 线宽 | 2.0（转发 `ShelfParams.PROGRESS_LINE_WIDTH_DP`） | 切片-25:19 |
| `ShelfSpineTokens.SPINE_HEIGHT_SCREEN_RATIO` | 占比 | 0.42f | 切片-25:20 |
| `ShelfSpineTokens.GOLD_DOT_DIAMETER_DP` | 金点直径 | 6f | 切片-25:19 金点 6dp |
| `ShelfSpineTokens.GOLD_DOT_MARGIN_DP` | 内缘留白 | 4f | 本分支几何档 |
| `ShelfSpineTokens.TITLE_MAX_CHARS` | 截断字数 | 12 | 本分支截断档 |
| `ShelfSpineTokens.titleColor` | 墨色 Long | `ComponentPalette.TEXT_PRIMARY #1A1410` | 转发既有调色板 |
| `ShelfSpineTokens.progressColor` | 朱砂 Long | `ComponentPalette.TEXT_ACCENT #C23B2E` | 转发既有调色板 |
| `ShelfSpineTokens.trackColor` | 云灰 Long | `ComponentPalette.TEXT_TERTIARY #9B9687` | 转发既有调色板 |
| `ShelfSpineTokens.goldDotColor` | 暖金 Long | `ComponentPalette.BRAND_GOLD #D4A54A` | 转发既有调色板 |

纯函数口径：
- `spineHeightDp(screenHeightDp: Int): Int`：`screenHeightDp <= 0` → 0；否则 `roundToInt(0.42 × screenHeightDp)`。
- `progressLineDp(progress: Float, spineHeightDp: Double): Double`：进度 NaN / 负 / >1 夹到 [0,1]；内高 ≤0 记 0；返回夹紧进度 × 内高。
- `truncateTitle(title, maxChars)`：≤maxChars 原样；超出取前 `maxChars-1` 字 + 「…」；`maxChars ≤ 1` 收为「…」。

---

## 四、单测清单与断言要点

测试类：`io.legado.app.ui2.shelfpage.ShelfSpineTokensTest`（纯 JVM，不引 Compose 运行时）。断言一律引用真实 token 常量，不写字面量副本。

1. `height ratio is forty two percent of screen`：占比常量 == 0.42f。
2. `height rounds forty two percent of seven hundred twenty dp screen`：屏高 720 → 脊高 302（0.42×720=302.4，四舍五入）。
3. `height falls back to zero on missing or negative screen height`：屏高 0 / 负数 → 0。
4. `progress line length is zero at progress zero`：进度 0、内高 200 → 线长 0。
5. `progress line length is half spine at half progress`：进度 0.5、内高 200 → 线长 100。
6. `progress line length fills spine at full progress`：进度 1、内高 200 → 线长 200。
7. `progress line clamps out of range and non finite progress`：NaN → 0；1.6 → 200；-0.2 → 0；内高 0 → 0。
8. `short title is kept verbatim`：「诗经」原样返回。
9. `long title keeps first chars and ends with ellipsis`：13 字 → 长度 12、末位「…」、首字保留。
10. `title at max char count is kept`：恰好 12 字原样返回。
11. `title sp and bold forward to shelf params`：`TITLE_SP == ShelfParams.TITLE_SP_TWO_COL`；`TITLE_BOLD == ShelfParams.TITLE_BOLD`；`PROGRESS_LINE_WIDTH_DP == ShelfParams.PROGRESS_LINE_WIDTH_DP`。
12. `colors forward to existing palette constants`：墨 / 朱砂 / 云灰 / 金四色分别等于对应 `ComponentPalette` 常量。
13. `empty raw list produces empty spine shelf`：空输入 → 空快照、`isEmpty` 为 true。
14. `blank title entry is dropped by validator and producer`：空白书名条目被剔除；合法条目保留；校验布尔与之一致。
15. `non finite progress entry is rejected`：NaN 进度条目被拒，产出空快照。
16. `produced book keeps identity and normalizes progress`：越界进度归一到 1、负未读归一到 0、脊宽抬到下限 `MIN_SPINE_WIDTH_DP`；复检通过。

既有测试未改：`ShelfBookTest`、`ShelfUiStateTest`、`ShelfGroupingTest`、`SpineGeometryTest` 等。

---

## 五、二阶 / 三阶影响推演

### 5.1 对书架宿主接线

- 新增 `RawSpineEntry / ShelfSpineProducer / ShelfSpineValidator / ShelfSpineShelf` 类型；宿主接真实 Room 书籍流时，把 `Book` 映射成 `RawSpineEntry` 再喂生产者。
- `ShelfScreen` 入参未变（仍 `ShelfUiState`），既有调用点不破坏；`fromSpine` 是新增工厂，不改既有构造路径。
- 三阶：宿主后续若要把书脊分支接入 `InkShelfFragment`，只需在 `toShelfBookUi` 同侧补一条 `RawSpineEntry` 映射，书脊渲染 / 校验 / 快照链复用本单。

### 5.2 对 BOOKCARD 已改的 ShelfTokens / 卡片

- 本单**未改** `main/bookshelf/ShelfTokens.kt`，也未改 `ShelfBookCard.kt`；主卡片视觉与 token 不受影响。
- 书脊颜色转发 `ComponentPalette`，与主卡片 `ShelfTokens` 同源（同一批 12 色语义 token），不撞值、不造第二套色板。
- 反例排查：若书脊与主卡片并排出现在同一屏，二者进度线同为朱砂 `TEXT_ACCENT`、轨道同为云灰 `TEXT_TERTIARY`，层级一致；未出现私有色值覆盖主卡片档位。

### 5.3 对 CI 时长

- 增量仅 1 个 JVM 测试类（16 个断言），无新依赖、无新资源、无新屏幕；单测时长增量可忽略。
- 无 Compose 节点测试（未引 `createAndroidComposeRule`），不抬高 androidTest 闸负载。

### 5.4 对后续维护成本

- 书脊几何 / 色值 / 截断档单源到 `ShelfSpineTokens`，后续调参只改一处；纯函数可在 JVM 直测，不必起真机 / 预览。
- 校验与生产分离：准入规则集中在 `ShelfSpineValidator`，新增条目类型只补映射，不复制夹紧 / 兜底逻辑。
- 维护风险：`ShelfSpineTokens` 与 `ShelfParams` 存在转发关系（字号 / 线宽），若后续 `ShelfParams` 档位调整，书脊自动跟随；不允许在书脊侧另写 sp / dp 字面量副本。

### 5.5 边界与兜底

- 空书架：`Content` 空列表 → `LazyRow` 不产出书脊槽位，不吞导航；空态仍由 `ShelfStates` 引导。
- 屏高缺失 / 非正：脊高回落 0，不抛异常、不产生负高。
- 进度 NaN / 越界：夹紧到 [0,1]，竖线不溢出书脊。
- 长书名：固定 12 字截断 + 省略号；未按屏高预算动态折行（见未闭合项）。

---

## 六、未闭合项 / 遗留

1. **宿主接线未落地**：ui2 `ShelfScreen` 目前仅由预览样例驱动；真实 Room 书卷流 → `RawSpineEntry` 的映射在 `InkShelfFragment` 一侧，本单未接。后续需补 Fragment / ViewModel 宿主把书架流灌进生产者。
2. **书脊宽度规格未落地**：规格 0.28 屏宽（切片-25:20）未在本分支实现；脊宽仍沿用 `ShelfBook.spineWidthDp`（下限 24dp）。主卡片走 `aspectRatio`，书脊分支未对齐该宽度档。
3. **长书名截断为固定字数**：未复用主卡片 `ShelfTitleFit` 的按高度预算折行；极小屏高 / 大字号缩放档下，12 字竖排仍可能偏挤，需后续按屏高预算动态收行数。
4. **`spineGild` 修饰符文件保留但已无调用**：本分支不再调用烫金描边；按 R6 未删历史件。是否清理另立单，避免本单夹带删件。
5. **竖排文字未做列位缓存**：切片-09:29 的列 / 字 x-y 缓存属阅读页性能优化，本分支书脊未涉及；长目录滚动场景如需再评估。
6. **CI 结论未知**：本地未编译、未跑单测（R1）；云端 CI 绿红与单测全绿状态待判定，本单不预写“通过”。

---

## 七、push 后远端 sha 对账

- 本地 HEAD：`6ef2fe9bf9fbe7877cb2f85097b00bb2bd05e2f4`
- 推送前 `git ls-remote origin wip/SPINE`：无此分支（新建）。
- 推送命令：`git push origin HEAD:wip/SPINE`（唯一一次 push）。
- 推送后 `git ls-remote origin wip/SPINE`：`6ef2fe9bf9fbe7877cb2f85097b00bb2bd05e2f4 refs/heads/wip/SPINE`。
- 对账结论：**远端 sha == 本地 HEAD**，一致。
- 未执行：`git reset --hard/--mixed`、未动主仓 index、未建删其他 worktree、未碰 `scratch/wt-*` 其他槽位。

---

## 八、收口（追加提交）

- 基线：上一提交 `6ef2fe9bf`；本单在 `wip/SPINE` 上追加一个提交，唯一一次 `git push origin HEAD:wip/SPINE`。
- 本地编译 / 单测：**未执行**（R1 禁本地编译；编译与单测只由云端 CI 判，本节不写“编译通过”）。CI 绿红待云端判定。

### 8.1 三项收口各做了什么

#### ① 书脊宽度按 0.28 屏宽落地（token 化）

- 新增 token 常量与计算函数（`state/ShelfSpineTokens.kt`）：
  - `SPINE_WIDTH_SCREEN_RATIO = 0.28f`（:49，切片-25:20「宽=屏宽×0.28」）；
  - `MIN_SPINE_WIDTH_DP = 24f`（:52，下限兜底）；
  - `spineWidthDp(screenWidthDp: Int): Int`（:98）：屏宽 ≤ 0（缺失 / 0 / 负值）回落 24dp，不出负宽 / 0 宽；`raw = round(0.28 × 屏宽)`；上限夹到屏宽本身（脊宽永不超过一屏）；下限上限倒挂时取下限，不抛异常。
- 消费点改调用 token（`view/ShelfSpine.kt`）：:57 读 `LocalConfiguration.current.screenWidthDp`，:65 `.width(spineWidthDp.dp)`；不再读 `book.spineWidthDp`。
- `ShelfBook.MIN_SPINE_WIDTH_DP`（`state/ShelfBook.kt:46`）改为转发 `ShelfSpineTokens.MIN_SPINE_WIDTH_DP`，不抄第二份 24dp 字面量。
- 单测（`ShelfSpineTokensTest.kt`）：
  - `width ratio is twenty eight percent of screen`：占比 == 0.28f；
  - `width rounds twenty eight percent of seven hundred twenty dp screen`：720dp → 202（0.28×720=201.6 四舍五入）；
  - `width falls back to floor on missing or negative screen width`：0 / -10 → 24；
  - `width stays within floor and screen bounds`：10dp → 下限 24；320 / 360 / 720 结果恒落在 [24, 屏宽]。

#### ② 长书名动态折行 / 截断预算

- 新增预算纯函数（`state/ShelfSpineTokens.kt`）：
  - `DOT_RESERVE_DP = 2×GOLD_DOT_DIAMETER_DP + 2×GOLD_DOT_MARGIN_DP`（:64，两枚金点 + 上下边距占位）；
  - `maxTitleChars(spineHeightDp: Int, fontScale: Float = 1f): Int`（:113）：可用高度先扣金点占位，再 ÷ 单行行高（`TITLE_LINE_HEIGHT_SP × fontScale`）向下取整，夹在 [1, `TITLE_MAX_CHARS`=12]；脊高 ≤ 0、行高 ≤ 0、fontScale NaN / 非正一律兜底 1 字档；脊高增大结果单调不减。
  - `truncateTitle(title, maxChars)`（:148）：预算 1 字时保留首字 + 省略号；空串原样返回。
- 消费点（`view/ShelfSpine.kt`）：:58 取 `LocalDensity.current.fontScale`，:59 算字数预算，:60 按预算截断；竖排逐字堆叠不溢出、不重叠。
- 空书名不出书脊：准入段 `ShelfSpineValidator.rawWellFormed` 剔空白书名（`state/ShelfSpineProducer.kt:34`），生产者不把空书名条目落快照。
- 单测（`ShelfSpineTokensTest.kt`）：
  - `title budget keeps at least one char on very short spine height`：脊高 200dp 预算 ≥ 1，长书名截断后非空、首字保留、末位省略号；
  - `title budget is monotonic non decreasing with taller spine`：720dp 预算 ≥ 200dp 预算；
  - `title budget caps at max chars on very tall spine`：20000dp → 上限 12；
  - `title budget guards non positive or nan font scale`：0f / NaN 与 1f 同口径；
  - `one char budget keeps first char and ellipsis`：预算 1 → 「春…」。

#### ③ 宿主接线（数据源 → RawSpineEntry 纯映射 + 桥接 + 空态不吞槽位）

- 纯映射（`state/ShelfSpineSource.kt`，不引 Room / Compose，JVM 可测）：
  - `SourceBookRecord`（:18）：宿主书卷拆出的纯数据字段；
  - `entry(record)`（:31）：身份键空白回落书名、再回落作者；未读负数收敛 0；
  - `entries(records)`（:45）：批量映射，原列表不改；
  - `progressOf(durChapterIndex, totalChapterNum)`（:52）：总章数 ≤ 0 → 0；越界 / 非有限夹到 [0,1]，与主卡片进度口径同尺；
  - `stableSeed(id, title)`（:64）：id 哈希 ×31 + 书名哈希，取非负 Long；同书同种子，禁 Random。
- 桥接（`state/ShelfSpineProducer.kt:96`）：`toUiState(raw, selectedId)` 走 `produce → ShelfUiState.fromSpine`，产出 `Content` 快照；空表 / 全不合规 → 空 Content。
- Room 薄适配（`main/bookshelf/ShelfSpineBookBridge.kt:20`）：`Book.toRawSpineEntry()`，字段回源 Book 实体签名（`bookUrl` 空白回落 `name`、`name`、`author`、`durChapterIndex`、`totalChapterNum`、`getUnreadChapterNum()`，均经 `git show HEAD:app/src/main/java/io/legado/app/data/entities/Book.kt` 只读核对）；归一 / 夹紧全归 `ShelfSpineSource`，宿主不抄第二把尺子。
- Fragment 接线（`main/bookshelf/InkShelfFragment.kt`）：:84 持有 `spineUiState` 快照；:147–152 既有 `LaunchedEffect(books, filterState)` 内，收窄后的书卷 `map { it.toRawSpineEntry() }` 经 `toUiState` 落快照，随书卷 / 筛选响应式重算。
- 视图侧（`view/ShelfScreen.kt`）：点击书脊沿既有 `ShelfEvent.Open(book.id)` 进书（:60 / :64）；`ContentRow` :54 空列表整支 `return`，不落空 `LazyRow` 吞槽位；顶栏导航不受影响。
- 单测（新增 `ShelfSpineSourceTest.kt`）：
  - `entry maps fields and normalizes progress`：5/10 章 → 0.6；
  - `entry id falls back to title then author`；
  - `entry negative unread converges to zero`；
  - `progress zero total chapter returns zero`；
  - `progress beyond total clamps to one`；
  - `stable seed is deterministic and non negative`；
  - `entries maps list preserving order`；
  - `producer bridge builds content ui state from raw entries`；
  - `producer bridge empty list yields empty content`。

#### ④ `spineGild` 死件核查（保留，未删）

- 定义面：`app/src/main/java/io/legado/app/ui2/shelf/spine/SpineGild.kt:30` `fun Modifier.spineGild(...)`。
- 调用面：仅同文件 :64 私有预览 `DemoSpine` 内 `.spineGild(enabled = true)` 自演示；`git grep -n spineGild HEAD -- '*.kt'` 排除本文件后**外部生产调用点为 0**。
- 按 R6「有调用就保留并在报告里说明」：**文件保留**。该自预览与修饰符同生共死，留待后续专单连同预览一起清理，本单不夹带删件。

### 8.2 本单新增 token 名与值（单源）

| token 名 | 类别 | 值 / 口径 | 出处 |
|---|---|---|---|
| `ShelfSpineTokens.SPINE_WIDTH_SCREEN_RATIO` | 占比 | 0.28f | 切片-25:20 |
| `ShelfSpineTokens.MIN_SPINE_WIDTH_DP` | 宽度下限 | 24f | 可读下限兜底 |
| `ShelfSpineTokens.DOT_RESERVE_DP` | 高度占位 | 20f（2×6 + 2×4） | 金点 + 边距 |
| `ShelfSpineTokens.maxTitleChars` | 字数预算 | 夹 [1, 12]，按脊高 ÷ 行高 | 本单动态预算 |

### 8.3 二阶 / 三阶影响推演

- **对书架滚动性能**：宽度与字数预算都是组合期纯算术（一次取整 / 一次除法），无测量回调、无布局监听；`LazyRow` 按需组合，空列表不产槽位。动态预算先于渲染收住字数，避免超长书名撑高脊列引发二次 measure / 重排。
- **对 BOOKCARD 已改的 ShelfTokens / 卡片**：本单未改 `main/bookshelf/ShelfTokens.kt`、`ShelfBookCard.kt`；书名行高口径与主卡片 `ShelfTitleFit.maxVerticalLines` 一致（字号 + 2sp × fontScale），两套卡片同源不撞档；书脊颜色仍只转发 `ComponentPalette`，未私造色板。
- **对宿主 Fragment 生命周期**：`spineUiState` 复用既有 `LaunchedEffect(books, filterState)` 重算，未新增协程订阅、未碰 `flowJob / groupJob` 句柄、未动 `onHiddenChanged` 与陀螺仪桥持牌；快照当前只写不读（网格屏未接书脊槽位），不影响现有 grid 渲染路径。
- **对维护成本**：宽度 / 字数预算 / 截断档单源到 `ShelfSpineTokens`，映射与夹紧归 `ShelfSpineSource`，后续调参只改一处；纯函数可 JVM 直测。遗留包袱：`ShelfBook` / `RawSpineEntry.spineWidthDp` 字段已不驱动渲染，仅为构造兼容保留（牵连 `screenshot` 模块未落盘的 `CoverageSnapshotPartL` 等快照测试，本单不强删），下单一并清构造参数。

### 8.4 未闭合项

1. **ui2 `ShelfScreen` 尚未被 Fragment / ViewModel 宿主渲染**：`InkShelfFragment` 当前仍挂网格 `BookshelfScreen`；`spineUiState` 快照已在 Fragment 侧备好，待书脊槽位接入时直喂 `ShelfScreen`。
2. **脊宽数据字段退役清理**：`ShelfBook` / `RawSpineEntry.spineWidthDp` 待下单一并移除构造参数（需同步未落盘的 screenshot 快照测试）。
3. **`spineGild` 修饰符 + 自预览**：待后续专单删除。
4. **CI 结论未知**：本地未编译、未跑单测（R1）；云端 CI 绿红与单测全绿状态待判定，本单不预写“通过”。

### 8.5 push 对账

- 推送前 `git ls-remote origin wip/SPINE`：`6ef2fe9bf9fbe7877cb2f85097b00bb2bd05e2f4 refs/heads/wip/SPINE`，与本地基线 HEAD 一致，无远端漂移。
- 本单 HEAD commit：`f4af503e571f324b1a51fed2a97fbbde38cbbadc`（父提交 `6ef2fe9bf`）。
- 推送命令：`git push origin HEAD:wip/SPINE`（本单唯一一次 push），远端回执 `6ef2fe9bf..f4af503e5 HEAD -> wip/SPINE`。
- 推送后 `git ls-remote origin wip/SPINE`：`f4af503e571f324b1a51fed2a97fbbde38cbbadc refs/heads/wip/SPINE`，**远端 sha == 本地 HEAD**，一致。
- 未执行：`git reset --hard/--mixed`、未动主仓 index、未建 / 删 worktree、未切分支、未碰 `scratch/wt-*` 其他槽位。
- 说明：提交挂起后按 R10 走 `write-tree → commit-tree -p HEAD → update-ref` 管线落提交；报告对账一节的远端 sha 在推送后回填到工作区文档，未二次提交、未二次 push。

---

## 九、收尾（追加提交）

- 基线 HEAD：`ddafec34833adc97188afcb872686e2ea76f935e`；推送前 `git ls-remote origin wip/SPINE` 与本地一致，无远端漂移。
- 本地编译 / 单测：**未执行**（R1 禁本地编译；编译与单测只由云端 CI 判，本节不写“编译通过”）。CI 绿红待云端判定。

### 9.1 三件收口各做了什么

#### ① 死字段 `spineWidthDp` 清理（已完成）

- 背景：渲染宽度已由 `ShelfSpineTokens.spineWidthDp(screenWidthDp)` 按屏宽现算（0.28 屏宽 + 24dp 下限兜底），`ShelfBook` / `RawSpineEntry` 上的脊宽字段不再被画面层读取。
- 删前调用面清单（`git grep -n spineWidthDp HEAD -- app/src/main app/src/test screenshot/src/test`，已剔除 token 函数与其消费者）：
  - `state/ShelfBook.kt:9,11,20,42,56,64`（KDoc、getter、构造参、后备字段、转发常量）；
  - `state/ShelfSpineProducer.kt:22,28,44,85`（RawSpineEntry 字段、校验宽度下限、映射传参、KDoc）；
  - `state/ShelfSpineSource.kt:40`（entry 构造 `spineWidthDp = 0f`）；
  - `skeleton/ShelfPreview.kt:77,78,79,80`（四条预览样例）；
  - `test/ShelfBookTest.kt:12,19,69,74`（helper 参 + 两条宽度断言）；
  - `test/ShelfGroupingTest.kt:18`、`test/ShelfUiStateTest.kt:24`、`test/ShelfSpineTokensTest.kt:192,193,205,213,220`；
  - `screenshot/.../CoverageSnapshotPartL.kt:303,304,324,325`。
- 改动落点：
  - `ShelfBook.kt:20`：删 `rawSpineWidthDp` 后备字段、`spineWidthDp` getter、构造参与 companion `MIN_SPINE_WIDTH_DP` 转发常量；公开构造收口为 6 参（`:40`–`:50`）。
  - `ShelfSpineProducer.kt:15`：`RawSpineEntry` 删脊宽字段；`isWellFormed`（`:39`）去掉脊宽下限复检；生产者映射（`:76`）去掉宽度传参。
  - `ShelfSpineSource.kt:33`：`entry` 构造去掉宽度兜底 `0f`。
  - 预览 / 单测 / 快照构造点同步去掉宽度实参；断言仍真实：进度夹档、未读收敛、身份回环保留；24dp 下限断言改指 token 常量 `ShelfSpineTokens.MIN_SPINE_WIDTH_DP`（`ShelfBookTest.kt:79`）。
- 保留未动（非死引用）：
  - token 函数 `ShelfSpineTokens.spineWidthDp(screenWidthDp)`（`ShelfSpineTokens.kt:98`）及其消费者 `ShelfSpine.kt:56,64`；token 下限常量 `:52`；`ShelfSpineTokensTest.kt:52,57,58,63,66,67`。
  - `core/render/SpineBendGeometry.kt:266,269,338,439,455,456,484,493` 与 `SpineBendGeometryTest.kt:31`：阅读页弯曲几何请求类型自带 `spineWidthDp: Double`，属渲染引擎另一套类型，与书架快照无关，未删。

#### ② `spineGild` 修饰符文件删除（已完成）

- 删前调用面（`git grep -n spineGild HEAD -- app/src/main app/src/test screenshot core`）：仅 `SpineGild.kt:30` 定义、`:64` 同文件私有预览自演示；`:77` / `:81` 两个 `@Preview` 私有件随文件同生共死。外部生产 / 测试调用点为 0。
- 动作：整文件 `app/src/main/java/io/legado/app/ui2/shelf/spine/SpineGild.kt` 从 index 移除（`git rm --cached`），含修饰符、`DemoSpine` 私有预览、两个 `@Preview`。

#### ③ ui2 ShelfScreen 书脊槽位（槽位侧已就绪；宿主直喂段未闭合）

- ShelfScreen 槽位侧核对（HEAD 已满足验收）：
  - 状态入参 `state: ShelfUiState`（`ShelfScreen.kt:25`）；Content 分派 `ContentRow`（`:42`）；
  - 空 Content 整支 early return，不落空 `LazyRow` 吞槽位（`:54`）；
  - 逐条 `items(state.books)` → `ShelfSpine`（`:59`–`:66`）；点按走 `ShelfEvent.Open(book.id)`（`:62`、`:66`）；长按 `ShelfEvent.LongPress(book.id)`（`:63`）。
- 三段透传链核对结果：
  1. **段一（宿主产快照）**：`InkShelfFragment.kt:151` `spineUiState = ShelfSpineProducer.toUiState(filtered.map { it.toRawSpineEntry() })`，`LaunchedEffect`（`:147`–`:152`）随书卷 / 筛选响应式重算。
  2. **段二（宿主喂屏）**：**未接通**。Fragment `setContent` 主体仍挂旧网格 `BookshelfScreen(`（`InkShelfFragment.kt:153`），`spineUiState` 只写不读；尚未把它作为 `state` 传给 `ShelfScreen`。
  3. **段三（屏内画书脊）**：见上 `ShelfScreen.kt:42 / :54 / :66`。
- 未接通原因（本单不半接）：
  - 契约锁：`HomeFastScrollerContractTest.kt:77` 断言 Fragment 源码含 `BookshelfScreen(`；`ShelfOverlaySearchTest.kt:187` 逐条断言 Fragment 源码残留搜索栈回调标记（attach / submit / 历史增删清 / retry / loadMore 等）。直接换体会使这两条 JVM 契约转红。
  - 功能缺口：新 ShelfScreen 尚未移植旧屏的本地搜索浮层、换源半屏、书摘卡、分组管理 / 聚合半屏入口、本地筛选 facet、视差开关；直接换主机会在宿主侧切掉这些入口（违反不砍功能）。
  - 处置：宿主直喂留待书架壳迁移专单；专单需同步：① 换体为 `ShelfScreen(state = spineUiState, onEvent = …)` 并 repoint 上述两条契约断言；② 旧屏入口按需移植到新壳；③ 退役旧 `BookshelfScreen` 及其孤儿回调（参照先例 `30a089e15` 旧壳退役单）。

### 9.2 单测变更

- `ShelfBookTest`：helper 去宽度参；删 `spine width below floor rises to floor` / `spine width above floor is kept` 两条；下限断言改指 token 常量；其余进度 / 未读 / 身份断言不动。
- `ShelfGroupingTest` / `ShelfUiStateTest` / `ShelfSpineTokensTest`：构造点去宽度实参；TokensTest 去掉产出书脊宽下限断言（字段已不存在）。
- `CoverageSnapshotPartL`：四条 `ShelfBook` 构造去宽度实参；排序 / 分组纯层断言不动。
- 未跑：本地未编译、未跑单测（R1）；以上断言均为静态口径核对，绿红待云端 CI。

### 9.3 二阶 / 三阶影响推演

- 对 screenshot 快照：PartL 构造点同步去参，帧内容（排序 / 分组纯层结果、顶栏）不依赖已删字段，出帧口径不变；`BookshelfSnapshotTest` 等直调旧 `BookshelfScreen` 的帧不受本单影响（旧屏文件未删）。
- 对书架布局：渲染宽度仍由 token 按屏宽现算，数据层少一个死字段，不改变脊宽 / 脊高 / 竖排排布；空 Content 不出 `LazyRow`，槽位不被空列表吞掉。
- 对宿主 Fragment 生命周期：本单未动订阅句柄（`flowJob` / `groupJob`），未动 `onResume` / `onPause` / `onHiddenChanged` 与陀螺仪桥持牌；`spineUiState` 复用既有 `LaunchedEffect` 重算，未新增协程。宿主换体未做，旧网格路径照常运行。
- 对维护成本：脊宽归一 / 下限只留 token 单源一处；`RawSpineEntry` / `ShelfBook` 构造参数收窄，后续新增条目类型不再抄宽度副本。
- 边界：token 屏宽 ≤0 / 负值仍回落 24dp 下限（`ShelfSpineTokens.spineWidthDp` 既有兜底未改）；core 阅读页脊宽几何与本单无关。

### 9.4 未闭合项

1. 宿主直喂 ShelfScreen：Fragment 仍挂旧网格 `BookshelfScreen`；`spineUiState` 待壳迁移专单接入（契约 repoint + 旧屏入口移植 + 旧件退役），锚点见 9.1③。
2. 新 ShelfScreen 功能移植：搜索浮层 / 换源半屏 / 书摘卡 / 分组管理 / 聚合半屏 / 本地筛选 / 视差开关尚未进新壳。
3. 长按菜单（置顶 / 导出批注 / 删除）与右滑删除粒子在书脊分支尚未接事件。
4. CI 结论未知：本地未编译、未跑单测（R1）；云端 CI 绿红与单测全绿待判定，本单不预写“通过”。

### 9.5 push 对账

（推送后回填）
