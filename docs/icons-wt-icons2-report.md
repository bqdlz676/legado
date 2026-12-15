# 图标接线回报（wip/zr-icons2 · 槽位 wt-icons2）

- 基线：d9db2898f；本槽 HEAD：b6e3f9f67（已 push 到 wip/zr-icons2，未碰 main）。
- 口径：映射对象只做「枚举/id → R.drawable」，界面侧只 `painterResource`；图标 `contentDescription = null`，语义由外层按钮/标题/条目承担；tint 走 ComponentTokens / GlobeTokens / CardTokens / InkExploreTokens，未新增裸色 hex。
- 范围：上一槽剩余 40 枚；本槽 35 枚真实上屏，5 枚暂无位置（理由/候选宿主/依赖条件见末节）。

## 一、40 枚逐枚状态（file:line 以本槽 HEAD 为准）

### 1. 画板 PAINT_TOOLS（11）
- PAINT_BRUSH 已上屏 — app/src/main/java/io/legado/app/ui/components/inkslate/InkSlateToolbar.kt:75（顶栏图标，映射 PaintToolIcons.iconFor(tool) :66）
- PAINT_LINE 已上屏 — InkSlateToolbar.kt:75
- PAINT_ARROW 已上屏 — InkSlateToolbar.kt:75
- PAINT_RECT 已上屏 — InkSlateToolbar.kt:75
- PAINT_CIRCLE 已上屏 — InkSlateToolbar.kt:75
- PAINT_TEXT 已上屏 — InkSlateToolbar.kt:75
- PAINT_ERASER 已上屏 — InkSlateToolbar.kt:75
- PAINT_UNDO 已上屏 — InkSlateToolbar.kt:183（底栏撤销 BarAction）
- PAINT_REDO 已上屏 — InkSlateToolbar.kt:189（底栏重做 BarAction）
- PAINT_EXPORT 已上屏 — InkSlateToolbar.kt:208（底栏导出 BarAction）
- PAINT 无位置（见末节 ①）

### 2. 弹窗 POPUP_ACTIONS（4）
- POPUP_COPY 已上屏 — app/src/main/java/io/legado/app/ui/book/read/TextActionMenu.kt:261（条目图标，映射 :96）
- POPUP_HIGHLIGHT 已上屏 — TextActionMenu.kt:261
- POPUP_SEARCH 已上屏 — TextActionMenu.kt:261
- POPUP_SHARE 已上屏 — TextActionMenu.kt:261

### 3. 推演 SIM_CONTROLS（5）
- SIM_PLAY 已上屏 — app/src/main/java/io/legado/app/ui/map/globe/host/ReplayConsole.kt:260；另见 app/src/main/java/io/legado/app/ui/map/replay/ReplayScreen.kt:498
- SIM_PAUSE 已上屏 — ReplayConsole.kt:260；ReplayScreen.kt:498
- SIM_NEXT 已上屏 — ReplayScreen.kt:524（暂停态单步/下一回合）
- SIM_AUTOROT 已上屏 — ReplayConsole.kt:296（自转开关前置图标）
- SIM_ROUTE 已上屏 — ReplayConsole.kt:319（路线汇总前置图标）

### 4. 文件类型 FILE_TYPES（3）
- TYPE_EPUB 已上屏 — app/src/main/java/io/legado/app/ui/book/info/BookInfoInkScreen.kt:452（来源行类型徽章，映射 :446；后缀由 BookInfoActivity.kt:853 按 originName 折算）
- TYPE_PDF 已上屏 — BookInfoInkScreen.kt:452
- TYPE_TXT 已上屏 — BookInfoInkScreen.kt:452

### 5. 体系色 SYSTEM_COLORS（6）
- COLOR_VERMILLION 已上屏 — InkSlateToolbar.kt:143（色条预设，SystemColorIcons.iconFor(preset)）
- COLOR_INK_GRAY 已上屏 — InkSlateToolbar.kt:143
- COLOR_FLOWER_BLUE 已上屏 — InkSlateToolbar.kt:143
- COLOR_VINE_YELLOW 已上屏 — InkSlateToolbar.kt:143
- COLOR_WARM_GOLD 已上屏 — InkSlateToolbar.kt:143
- COLOR_STONE_BLUE 已上屏 — InkSlateToolbar.kt:143
- 体系色图标内嵌规格原色，不 tint，避免覆盖图标色值；preset ↔ 图标对应由 SystemColorIconsTest 逐项钉死。

### 6. 单件（8）
- ANNOTATE 已上屏 — app/src/main/java/io/legado/app/ui/book/read/ink/InkHighlightActionMenu.kt:48（批注条目前置卷轴图标）
- THEME_SWATCH 已上屏 — app/src/main/java/io/legado/app/ui/book/read/ink/D20ThemePanel.kt:56（阅读主题按钮前置色块图标，tint 取该主题真实底色）
- TOGGLE_LAYOUT 已上屏 — app/src/main/java/io/legado/app/ui/book/read/ink/D20ModePanel.kt:65 与 :82（古籍竖排/现代横排两档前置排版图标）
- TOPIC_BATTLE 已上屏 — app/src/main/java/io/legado/app/ui/card/BattleCard.kt:191（战役横卡标题前置双剑五星）
- TOPIC_MARX 已上屏 — app/src/main/java/io/legado/app/ui/card/TopicMarxCard.kt:110（马克思卡前置双竖线双尖角）
- STATE_NOTFOUND 已上屏 — app/src/main/java/io/legado/app/ui/card/EmptyStateCard.kt:151（未找到变体主视觉，替换原自绘金点）
- SYNC 无位置（见末节 ②）
- STATE_EMPTY 无位置（见末节 ③）

### 7. 地球仪图层 GLOBE_LAYERS（2）
- GLOBE_ATMOS 无位置（见末节 ④）
- GLOBE_CLOUD 无位置（见末节 ⑤）

### 8. 名物 CAT_ALLUSION（1）
- CAT_ALLUSION 已上屏 — app/src/main/java/io/legado/app/ui/main/explore/InkExploreCards.kt:315（典故专题通栏卡标题前置毛笔墨迹）

## 二、新增映射对象与单测清单（8 组，纯 JVM，JUnit4）

- app/src/main/java/io/legado/app/ui/components/inkslate/PaintToolIcons.kt
  - 测试：app/src/test/java/io/legado/app/ui/components/inkslate/PaintToolIconsTest.kt（七工具枚数/去重/逐项对应；撤销/重做/导出独立且不与工具图标重复）
- app/src/main/java/io/legado/app/ui/components/inkslate/SystemColorIcons.kt
  - 测试：app/src/test/java/io/legado/app/ui/components/inkslate/SystemColorIconsTest.kt（六色枚数/去重/逐项对应，防花青挂石青、藤黄挂暖金）
- app/src/main/java/io/legado/app/ui/book/read/PopupActionIcons.kt
  - 测试：app/src/test/java/io/legado/app/ui/book/read/PopupActionIconsTest.kt（四件齐全/去重/逐项对应，其余条目回落 null）
- app/src/main/java/io/legado/app/ui/map/SimControlIcons.kt
  - 测试：app/src/test/java/io/legado/app/ui/map/SimControlIconsTest.kt（五槽齐全/去重/逐项对应）
- app/src/main/java/io/legado/app/ui/book/info/FileTypeIcons.kt
  - 测试：app/src/test/java/io/legado/app/ui/book/info/FileTypeIconsTest.kt（三类型齐全/去重/大小写与前导点归一化/未知格式 null）
- app/src/main/java/io/legado/app/ui/book/read/ink/ReaderActionIcons.kt
  - 测试：app/src/test/java/io/legado/app/ui/book/read/ink/ReaderActionIconsTest.kt（三单件齐全/去重/逐项对应）
- app/src/main/java/io/legado/app/ui/card/TopicIcons.kt
  - 测试：app/src/test/java/io/legado/app/ui/card/TopicIconsTest.kt（三槽齐全/去重/逐项对应）
- app/src/main/java/io/legado/app/ui/card/StateIcons.kt
  - 测试：app/src/test/java/io/legado/app/ui/card/StateIconsTest.kt（仅 NotFound 取图标，EmptyShelf/Offline 回落 null）

## 三、二三阶影响

- 布局密度：画板顶栏由纯文字改为 18dp 图标 + 12sp 文字，44dp 槽位内纵向叠排；底栏撤销/重做/导出同口径。详情页来源行多一枚 14dp 类型徽章 + 后缀小字；弹窗/推演/卡片行前置 18dp 图标，行内 spacedBy 8dp。
- 窄屏 / 200% 字号：卡片标题保留 weight(1f) 与右侧箭头，图标固定 18dp 不参与伸缩；详情徽章与来源签同排，超长后缀由标签/省略兜底；弹窗长条目文字仍占主行宽。推演播放/暂停外层 Box 保 48dp 可点区，内层图标 20dp 居中，避免固定尺寸把触控面压到字形大小。
- 无障碍播报：所有图标 contentDescription=null，读屏语义由外层按钮、标题、条目文字承担，不重复播报；推演控制行保留 semantics「播放/暂停/下一回合/自转开关」读屏名。
- 配色：tint 全部走既有 token；体系色与未找到主视觉图标不 tint（内嵌规格原色），无新增裸 hex。
- 回归面：BookInfoInkUi 新增 fileType 带默认值 null，既有具名参数构造的测试不受影响；未触碰禁改清单（VerticalPageView / InkTextPageSurface / NightPaper / InkOfflinePolicy / HorizontalEmptyStates / InkEmptyStates / InkA11y / OpenBudget）。

## 四、暂无位置的 5 枚（理由 + 候选宿主 + 依赖条件）

- ① PAINT（铅笔，规格=阅读页工具栏画板入口）：新壳尚无拉起画板/批注编辑器的菜单项，画板宿主自身也无标题栏入口。候选宿主=阅读壳顶栏/底栏「画板」入口按钮。依赖=新壳补一个拉起画板 Activity/面板的菜单项，再接 PAINT 图标。
- ② SYNC（同步环，规格=书架页同步）：书架页眉现有按钮为跳转/搜索/筛选/统计/画廊/分组/印章/书评，无同步入口；刷新只走下拉与重试回调。候选宿主=书架页眉同步按钮。依赖=页眉补同步动作入口，回调接到书架同步/刷新。
- ③ STATE_EMPTY（空书架「空」字图标）：空书架主视觉仍是 slice-25 规格的 96dp 书脊线稿，24dp 空字图标无独立槽位，挤入会破坏书脊构图。候选宿主=空书架主视觉位。依赖=slice-24 与 slice-25 空态视觉口径对齐，确认主视觉改用「空」字图标后再接。
- ④ GLOBE_ATMOS（大气开关）：地球仪无大气/云层可见性开关 UI，MapLayer 仅六枚 chips，无对应条目。候选宿主=地图 LayerChipRow 图层开关行。依赖=scene/snapshot 补大气可见性状态与 MapLayer 条目。
- ⑤ GLOBE_CLOUD（云层开关）：同 ④。候选宿主=LayerChipRow。依赖=scene/snapshot 补云层可见性状态与 MapLayer 条目。

## 五、62 枚总上屏率

- 上一槽已上屏 22 枚：音频三态 3、地图三态 3、名物类目 16。
- 本槽上屏 35 枚；累计 57/62。
- 暂未上屏 5 枚：PAINT、SYNC、STATE_EMPTY、GLOBE_ATMOS、GLOBE_CLOUD（理由与依赖见上）。
- 上屏率：57 ÷ 62 ≈ 91.9%。
