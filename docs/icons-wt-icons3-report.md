# 图标接线回报（wip/zr-icons3 · 槽位 wt-icons3）

- 基线：cff77f03e（已含前两批 57 枚接线）；本槽分支 `wip/zr-icons3`，未碰 main。
- 口径：映射对象只做「枚举/id → R.drawable」，界面侧只 `painterResource`；图标 `contentDescription = null`，语义由外层按钮 / 标题 / 条目承担；tint 走既有 ComponentTokens / ShelfTokens / GlobeTokens，未新增裸色 hex。
- 范围：前两批遗留的 5 枚无宿主图标；本槽 2 枚真接通上屏，3 枚以「入口 + 禁用 / 提示态 + 说明」落位，依赖链逐条写明。

## 一、5 枚逐枚状态（file:line 以本槽 HEAD 为准）

### 1. PAINT（画板总入口）—— 真上屏
- 落点：阅读壳「更多」轻菜单半屏新增「画板」条目，图标 `ReaderActionIcons.iconFor(ReaderAction.PAINT)`。
  - 条目陈列：app/src/main/java/io/legado/app/ui/book/read/ink/InkMoreMenuSheet.kt:91
  - 映射：app/src/main/java/io/legado/app/ui/book/read/ink/ReaderActionIcons.kt:37（`ReaderAction.PAINT` → `InkIconSet.PAINT`）
  - 宿主接线：app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:570（`onOpenPaint` 回调）→ `openPaintSlate()` InkReadActivity.kt:975
- 触达路径：阅读页 → 底栏「更多」→ 更多菜单「画板」条目 → 拉起既有墨板宿主 `PaintActivity`（AndroidManifest 已注册，`exported=false` 内部跳转）。
- 兜底行为：Intent 带当前书名 / 章节名 extras 供批注元信息装配；无当前书时回落自由画板，宿主不崩；`startActivity` 包 `runCatching`，失败弹「画板暂时打不开，请稍后再试」toast。
- 依赖链 / 未闭环项：正文纯文本（`EXTRA_PAGE_TEXT`）与页截图（`EXTRA_BG_IMAGE`）两个 extras 本轮未带入——阅读壳尚无页截图抓取链路；`PaintActivity` 侧缺这两个入参时按自由画板 / 无批注元信息回落，不报错。
- 为什么挂更多菜单：阅读壳顶 / 底栏本轮无画板槽位，更多菜单是壳内既有条目陈列层；按任务口径未新造画板界面，宿主复用既有 `InkSlateTopBar` / `InkSlateBottomBar` 那一套。

### 2. SYNC（同步环）—— 占位性质：入口在位，点击只弹未开启提示，不触发同步动作
- 落点：书架页眉同步环按钮，位于「印」信之后、复习微标之前。
  - 按钮：app/src/main/java/io/legado/app/ui/main/bookshelf/BookshelfScreen.kt:1201（`SyncGlyphButton`），陈列 :954
  - 映射 / 闸门：app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfActionIcons.kt:14（`sync`）、:26（`ShelfSyncGate`）
  - 宿主回调：app/src/main/java/io/legado/app/ui/main/bookshelf/InkShelfFragment.kt:180（`onSync = { toastOnUi(ShelfSyncGate.HINT) }`）
- 触达路径：书架页页眉右侧图标排 → 同步环。
- 兜底行为：点击弹 `ShelfSyncGate.HINT`（「云端书架同步尚未开启，当前仅支持本地刷新」）；闸门 `enabled=false`，单测钉死，不接任何同步 / 刷新动作。
- 依赖链（尚缺的功能）：仓内未实现云端书架同步——无账号体系、无 WebDAV / 远端书卷与阅读进度双向同步链路（`app/src/main/java` 全量检索 `syncBooks / bookSync / 书架同步 / 云端同步` 零命中）。落地条件：数据层补书卷 + 进度同步链路后，把 `ShelfSyncGate.enabled` 翻真、回调改接同步动作，提示文案退役。
- 诚实标注：**本枚是占位入口，不是可用同步按钮**；本轮未伪装成已接通。

### 3. STATE_EMPTY（空态主视觉）—— 真上屏
- 落点：空书架变体主视觉区，24dp「空」字图标叠在 96dp 书脊线稿右下角，线稿构图不拆。
  - 叠加渲染：app/src/main/java/io/legado/app/ui/card/EmptyStateCard.kt:121
  - 映射：app/src/main/java/io/legado/app/ui/card/StateIcons.kt:21（`EmptyKind.EmptyShelf` → `InkIconSet.STATE_EMPTY`）
- 触达路径：书架无书 / 空列表 → `EmptyStateCard(EmptyKind.EmptyShelf)` 主视觉区。
- 兜底行为：映射回落 `null` 时 `?.let` 不渲染图标，书脊线稿保留，空态不空白、不崩；图标内嵌暖金原色不 tint，`contentDescription=null`，竖排主标题承担读屏语义。
- 依赖链：无新增依赖；离线变体（`EmptyKind.Offline`）仍保留既有朱砂断环自绘主视觉，映射回落 null，未改动。

### 4. GLOBE_ATMOS（大气开关）—— 占位性质：入口可见，禁用态，不翻状态、不碰快照
- 落点：地球仪图层开关行（`LayerChipRow`）大气 chip，前置 `InkIconSet.GLOBE_ATMOS`。
  - 映射：app/src/main/java/io/legado/app/ui/map/globe/host/GlobeLayerIcons.kt:18
  - 禁用陈列：app/src/main/java/io/legado/app/ui/map/globe/host/GlobeScreenHost.kt:679（`disabled` 判定）、:680（图标取 `GlobeLayerIcons`）
  - 枚举 / 开关登记：app/src/main/java/io/legado/app/ui/map/globe/host/MapLayerToggles.kt:103（`ATMOSPHERE("大气")`）、:45（默认关登记）
- 触达路径：舆图 / 地球仪界面 → 底部（壳内）或顶部（非壳）图层 chips 行 → 「大气」chip。
- 兜底行为：chip 不挂 `pointerInput`，点击不响应、不翻转开关；语义标注「待接线」；默认关，`apply()` 不读不动它。
- 依赖链（尚缺的状态）：`GlobeScene` 与 `FrameSnapshot` 目前只有大气渲染规格 `AtmosphereSpec`（半径 / 辉光 / Rayleigh 高度），**没有大气可见性布尔状态位**；渲染 pass 也无对应开关入口。落地条件：scene / snapshot 补 `atmosphereVisible`（或扩展既有 `layerMask` 字段）后，在 `MapLayerToggles.apply()` 接大气层归零，再放开 chip 点击。
- 诚实标注：**本枚是禁用待接线入口，不代表大气层可被开关**。

### 5. GLOBE_CLOUD（云层开关）—— 占位性质：入口可见，禁用态，不翻状态、不碰快照
- 落点：图层开关行云层 chip，前置 `InkIconSet.GLOBE_CLOUD`。
  - 映射：app/src/main/java/io/legado/app/ui/map/globe/host/GlobeLayerIcons.kt:19
  - 禁用陈列：GlobeScreenHost.kt:679、:680
  - 枚举 / 开关登记：MapLayerToggles.kt:104（`CLOUD("云层")`）、:46（默认关登记）
- 触达路径：同 GLOBE_ATMOS，图层 chips 行「云层」chip。
- 兜底行为：同大气——禁用、不翻状态、语义「待接线」、默认关、`apply()` 不触碰。
- 依赖链：`CloudSpec` 只有半径 / 转速 / 不透明度 / 阴影参数，**无云层可见性布尔**；落地条件同大气：scene/snapshot 补云层可见性状态位后接 `apply()` 归零并放开点击。
- 诚实标注：**本枚是禁用待接线入口，不代表云层可被开关**。

## 二、新增 / 扩编单测清单（纯 JVM，JUnit4，真断言）

- app/src/test/java/io/legado/app/ui/book/read/ink/ReaderActionIconsTest.kt（扩编）
  - 四槽位齐全、不重复、资源 id 为正；逐枚对应 ANNOTATE / THEME_SWATCH / TOGGLE_LAYOUT / PAINT。
- app/src/test/java/io/legado/app/ui/card/StateIconsTest.kt（扩编）
  - NotFound → STATE_NOTFOUND；EmptyShelf → STATE_EMPTY；Offline 回落 null。
- app/src/test/java/io/legado/app/ui/main/bookshelf/ShelfActionIconsTest.kt（新增）
  - `ShelfActionIcons.sync` == `InkIconSet.SYNC` 且 >0；`ShelfSyncGate.enabled` 为 false、提示文案非空。
- app/src/test/java/io/legado/app/ui/map/globe/host/GlobeLayerIconsTest.kt（新增）
  - ATMOSPHERE → GLOBE_ATMOS、CLOUD → GLOBE_CLOUD；其余六层回落 null；pinned 两枚不重复；新层默认关且登记在 toggles 的 disabled 集合。

## 三、二三阶影响

- 布局密度：阅读更多菜单新增一行（画板）；书架页眉新增一枚 20dp 图标钮（48dp 热区，与既有印信同档）；图层 chips 行由六项扩到八项，行内改挂 `horizontalScroll` 防窄屏 / 大字裁尾；空书架主视觉多一枚 24dp 叠加图标，书脊线稿与竖排文案不动。
- 窄屏 / 200% 字号：页眉图标钮固定 48dp 热区、可视 20dp 不参与伸缩；图层行可横滚；空态叠加图标不挤压竖排标题与行动按钮。
- 无障碍播报：所有新增图标 `contentDescription=null`，读屏语义由外层按钮 / 条目文字承担；图层 chip 语义带「开 / 关 · 待接线」说明；同步钮语义「书架同步 · 触发书架同步」。
- 配色：tint 全部走既有 token（菜单行取 InkTokens.textPrimary，同步钮取 ShelfTokens.brandCopper，图层 chip 取 GlobeTokens.brandGold / textTertiary）；STATE_EMPTY 与 STATE_NOTFOUND 同口径内嵌原色不 tint；无新增裸 hex。
- 回归面：`InkMoreMenuSheet` 新增参数均为可选（`onOpenPageTurn` / `onOpenPaint` 默认 null），ReadBookActivity / ReadMenu 两处既有调用不传新回调，行为不变；`MapLayerToggles` 新增构造参数默认值，`GlobeHostController.layerToggles = MapLayerToggles()` 既有构造不受影响；未触碰禁改清单（VerticalPageView / InkTextPageSurface / InkReaderShell / InkReaderBook / InkReadController / ReaderShellHost / NightPaper / OpenBudget / InkOfflinePolicy / HorizontalEmptyStates / InkEmptyStates / InkA11y）。

## 四、62 枚总上屏率

- 前两批累计上屏 57 枚。
- 本槽 5 枚均已有界面引用并出现在界面：真接通 2 枚（PAINT、STATE_EMPTY），占位 / 禁用待接线 3 枚（SYNC、GLOBE_ATMOS、GLOBE_CLOUD）。
- 按「图标进入界面」口径：62 / 62 ≈ 100%。
- 按「动作真实接通」口径：59 / 62 ≈ 95.2%；3 枚占位的依赖链见第一节 ②④⑤，链路落地后接回调 / 状态位即可转正，不需要重做界面。

### 占位性质汇总（诚实标注）

- SYNC：占位入口——点击弹未开启提示，无同步动作；依赖云端书架同步（账号 / WebDAV 书卷与进度双向同步）链路。
- GLOBE_ATMOS：禁用待接线——依赖 scene/snapshot 大气可见性状态位。
- GLOBE_CLOUD：禁用待接线——依赖 scene/snapshot 云层可见性状态位。
