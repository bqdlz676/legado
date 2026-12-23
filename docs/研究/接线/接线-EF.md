# 接线 EF · 磨砂 backdrop 采样收口 + spring 命名规格闭合核查

## 概览

- 开工锚定：任务给定 main = `f1d1702e4591b23848e92f53e5b36be7a481d782`；建树时 main 推进至 `bbb9c0d14cf6b83c11b28f18900c4a1d1efffe38`（f1d1702e4 为其祖先，区间内无本批六件路径的提交），父提交钉建树时实测 main；本批未 checkout / worktree / merge / reset。
- 交付引用：`refs/heads/integ/EF`，单树单父（`commit-tree -p main`，只给一个父）；提交 / 树哈希以 `update-ref` 结果为准。未动 main、未 push。
- 变更域（仅下列六件入树）：
  - 改 `app/src/main/java/io/legado/app/ui/components/material/FrostMaterial.kt`（新增 `BackdropFrostPanel` 背景副本采样层；`FrostPanel` 前景拆独立图层；边界文档按 EF 核查改写）
  - 改 `app/src/main/java/io/legado/app/ui/components/FrostGlass.kt`（委托层边界口径同步，指向 `BackdropFrostPanel`）
  - 改 `app/src/main/java/io/legado/app/ui/book/read/ink/InkFrost.kt`（边界说明改写；X95 预设纸色逻辑原样保留 main 基线，不带入工作树 sibling 漂移）
  - 改 `app/src/main/java/io/legado/app/ui/card/CardGlass.kt`（main 树内卡片域磨砂件，边界说明改写；任务清单所写 `CardFrost.kt` 在 main 树的对应件即此件，理由见第一节末）
  - 新增 `screenshot/src/test/java/io/legado/app/ci/screenshot/EffectClosureSnapshotPartA.kt`（磨砂 3 帧 + spring 三档中段帧）
  - 本回执 `docs/研究/接线/接线-EF.md`
- 未入树：`ui/components/motion/InkMotion.kt`、`ui2/skin/modifier/InkGlow.kt` 与 main 基线逐字节相同（hash 比对 SAME），无改动；工作树里 untracked 的 `ui/card/CardFrost.kt` 属 sibling 批次副本，main 树不存在、main 代码也无 `cardFrostBlur` 引用，本批不夹带。
- 纪律：未跑 `gradlew` / `gradle` / `javac` / `kotlinc`；未动排版引擎、未动 3D 地形、未动位图资源。

## 一、磨砂方案判定：公共 API 无按视图 backdrop 采样，落地为「背景副本采样」近似

### 1.1 API 证据（逐条回源）

- Compose 官方模糊文档（`https://developer.android.com/develop/ui/compose/graphics/blur/overview`）原文口径：`Modifier.blur` blurs the content that a composable draws itself（图片 / 文字 / 形状 / 子 composable），称 surface / layer blur，**as distinct from a backdrop blur, which blurs whatever is drawn behind a composable**。即现有 `frostMaterial` / `cardGlass` / `frostedSurface` 上挂的模糊层，模糊对象是本层自身绘制内容。
- `RenderEffect.createBlurEffect`（AOSP `graphics/java/android/graphics/RenderEffect.java`，`https://android.googlesource.com/platform/frameworks/base/+/master/graphics/java/android/graphics/RenderEffect.java`）：不传 `inputEffect` 时，"all drawing commands issued with a RenderNode that this RenderEffect is installed in will be blurred"——仍然是本 RenderNode 自身命令，不含节点之外的背板像素。
- 窗口级模糊（`Window.setBackgroundBlurRadius` / `blurBehindRadius`）作用于**整个窗口后方**，不是同窗口内某个兄弟视图的背板；标题栏 / 浮层挂透明 modifier 不会自动采样后面的页面。
- 结论：Android 公共 API 没有「按视图读取已经合成在它背后的像素」的通道；硬件合成管线里背板像素不向单个视图回读。

### 1.2 本批落地：做法 B · 背景副本进模糊层

`FrostMaterial.kt` 新增 `BackdropFrostPanel(backdrop, modifier, shape, radius, enabled, content)`，层序自下而上对齐 core `FrostedBlurSpecContract.BlurLayerRole`：

1. 背景采样层：`backdrop` 槽内容裁剪到面板形状，API 31+ 在**这份背景副本**上挂 `Modifier.blur` 真高斯——模糊对象是背景像素，不再是面板 wash 或前景；
2. 毛玻璃叠层：`frostBase` 三层半透底 + `PaperGrain` 颗粒 + 暖金描边；
3. 前景内容：独立图层，不进模糊层，文字 / 图标保持锐利。

判定口径：**这是背景副本采样（做法 B），视觉等价于 backdrop 磨砂，但不是像素回读式真 backdrop**。`backdrop` 槽只允许放无状态声明式装饰（色条 / 渐变 / 静态图案）；含滚动 / 手势 / 动画状态的背景不能复制进槽，否则双份组合各自维护状态。

### 1.3 旧 surface 路径保留并标注近似

- `frostMaterial` / `FrostPanel` / `CardGlass.cardGlass` / `InkFrost.frostedSurface`：仍是自身层模糊（surface blur），拿不到面板之外兄弟层的背板像素，属近似磨砂；KDoc 已逐条写明边界，不伪造背后采样。
- `FrostPanel` 本批把前景内容从模糊 wash 层拆到独立 `Box`：旧结构里前景子内容和 wash 同层，会被自身层模糊一起磨软；拆分后背景叠层与前景各占一层，前景保持锐利。
- 做法 A（AndroidView 自绘 View，`parent.draw(Canvas)` 离屏截获真实背板 → `RenderNode` + `RenderEffect` 模糊贴回）本批**未采用**，理由：
  - 截获需每帧整棵父层级遍历重绘进软件位图，滚动 / 动画背板下成本随层级线性上升，且失效耦合父层 `draw` 回调， Compose 重组时序里没有可靠挂钩点；
  - 截获位图会把同层兄弟内容一并采入，无法按 z 序只取面板之下的层；
  - 盲写无本地编译校验，RenderNode 位图生命周期 / 回收 / 内存压力路径缺陷风险高；
  - 快照（layoutlib）不执行 RenderEffect，该路径在帧内同样验不到。
  留作观察项：若后续真背板磨砂成为硬需求，先在独立 `ui/components/material/` 件内做受控原型（静态背板、位图复用、低档降级），再接调用点。

### 1.4 任务清单 `CardFrost.kt` 与 main 树的对应关系

- main 树内卡片域磨砂件是 `ui/card/CardGlass.kt`（`Modifier.cardGlass`，8dp 档，九张已接卡走此件）；`git ls-tree main` 无 `CardFrost.kt`，main 全树 grep 无 `cardFrostBlur` 引用。
- 工作树 `ui/card/CardFrost.kt` 是 sibling 批次（D29 口径）的未并入副本；按 E2 既定口径「工作树前序批次漂移不随本批夹带，随对应 sibling 分支并入」，EF 树不新增该文件，只改 main 已有的 `CardGlass.kt` 边界说明。

### 1.5 快照降级

Paparazzi / layoutlib 不执行 RenderEffect 高斯，帧内模糊层不生效；分层半透底 + 颗粒承担磨砂观感。真机模糊效果不在快照帧内断言，避免把 layoutlib 不支持误判为实现缺陷。

## 二、spring / tween 收口清单（main 基线：f1d1702e4；建树父提交 bbb9c0d14，区间未改动这些站点）

### 2.1 已收口状态

- 命名规格单源仍是 `ui/components/motion/InkMotion.kt` 六组语义档（press / lift / reveal / sheet / page / glow），下辖 `pressSpring` / `pressFadeTween` / `liftSpring` / `revealSpring` / `revealTween` / `sheetSpring` / `pageSpring` / `glowBreathTween` 八个访问器；本批比对 main 基线逐字节相同，未发现规格内裸参数自造。
- 本批允许改动路径内（`material/`、`motion/`、`InkFrost.kt`、`FrostGlass.kt`、`CardGlass.kt`、`InkGlow.kt`）无裸写 `spring(...)` / `tween(...)` 残留。
- 合同层 `MotionSpec` 七档（PRESS / SHEET / BUBBLE / PAGE / PANEL / TOAST / MAP_RISE）不动；`springSpecFor` 参数化调用不重复收口。

### 2.2 待迁站点登记（边界外文件，本批未改；原参数 → 目标档）

规则：只收有明确命名语义的站点（按压 / 进场 / 揭示 / 半屏 / 翻页 / 辉光）；纯数值编排（粒子循环、骨架 shimmer、长周期淡入、spec 参数化件）不动。统一时**不为迁就旧值放宽档位**；迁移动作在下一批组件批次执行，每站迁移后视觉等价或更好。

#### 按压（pressSpring / pressFadeTween）

- `ui/config/settings/SettingControls.kt:379` 滑块 thumb 形状：裸 `spring(MediumBouncy 0.55, StiffnessMediumLow 200)` → `InkMotion.pressSpring()`（400 / 0.85 近临界阻尼，小行程回位不晃）。
- `ui/config/settings/SettingControls.kt:435` 按压泛色：`tween(DURATION_MICRO 120, cardEnterEasing)` → `InkMotion.pressFadeTween()`。
- `ui/components/InkButton.kt:121` 按压泛色：`tween(DURATION_MICRO 120, cardEnterEasing)` → `pressFadeTween()`。
- `ui/components/InkCard.kt:68` 按压泛色：同上 → `pressFadeTween()`。
- `ui/book/read/ink/InkTouch.kt:51` 按压泛色：`tween(InkTokens.DURATION_MICRO 120)` → `pressFadeTween()`。
- `ui/card/CardMotion.kt:53` 按压缩放、`:67` 按压泛色：`CardTokens.cardSpring 0.80/360` → 按压形状走 `pressSpring()`；泛色走 `pressFadeTween()`。
- `ui2/backuppage/view/BackupActionCard.kt:84`、`ui2/detail/view/DetailActions.kt:149`、`ui2/settingspage/view/SettingRow.kt:91`、`ui2/toc/view/TocRow.kt:50`、`ui2/typo/adjust/TypeAdjuster.kt:46`：`spec.motion.springStiffness/Damping` 参数化按压件 → 待 skin 规格与 `pressSpring` 对齐后接入；本批保留 spec 单源，不裸填。

#### 揭示 / 进场（revealSpring / revealTween）

- `ui/card/BookCard.kt:101` 卡片倾角：`cardSpring 0.80/360` → `revealSpring()`。
- `ui/card/CardBase.kt:124` 卡片 elevation：`cardSpring 0.80/360` → `revealSpring()`。
- `ui/card/CardBase.kt:134` 卡片 lift：`cardSpring 0.80/360` → `liftSpring()`（离纸抬起行程，E2 已登记此候选）。
- `ui/card/ClassicCard.kt:76` 倾角：`cardSpring 0.80/360` → `revealSpring()`。
- `ui/map/globe/astro/ui/cosmo/GuaStrip.kt:101` 行高亮：`cardSpring 0.80/360` → `revealSpring()`。
- `ui/map/globe/astro/ui/cosmo/JieqiDial.kt:81` 指针：`cardSpring 0.80/360` → `revealSpring()`。
- `ui/map/globe/host/GlobeScreenHost.kt:420` 页签透明度：`cardSpring 0.80/360` → `revealSpring()`。
- `ui/components/InkCard.kt:74` 溶解进场：`tween(DURATION_CARD 250, cardEnterEasing)` → `revealTween()`。
- `ui/components/InkToast.kt:102` 进场：`tween(DURATION_CARD 250, cardEnterEasing)` → `revealTween()`。

#### 半屏 / 面板进出（sheetSpring）

- `ui/components/InkHalfSheet.kt:119` / `:132` 面板升起落下：`tween(RISE_DURATION_MS, cardEnterEasing)` → `sheetSpring()`。
- `ui/main/chrono/ChronoGlassDock.kt:74` / `:82` Dock 进出：`spring(ChronoTokens 0.34/380)` → `sheetSpring()`（整段大行程；0.34 高欠阻尼 overshoot 在 Dock 贴底时抖动，迁到 0.72/320 后落稳）。

#### 翻页（pageSpring）

- `ui/main/bookshelf/ShelfBookCard.kt:138` 点进放大：`tween(PAGE_MS, cardReveal)` → `pageSpring()`（E2 已登记候选）。

#### 保留不动（纯数值 / 编排 / 参数化 / 专用物理机）

- 按压回弹以外的专用弹簧：`ChronoGlassDock.kt:92` 过冲 `MediumBouncy/300`、`:94` `stiffness=300` 默认阻尼、`:148` `StiffnessHigh` + `visibilityThreshold`——过冲状态机与可见性阈值专用，不套通用档。
- 合同 BUBBLE：`ui/map/MapShellActivity.kt:695` `ComponentPalette.BUBBLE 0.55/300`；`InkMotion` 六档未立 bubble（欠阻尼过冲档），保留合同参数化调用，登记缺口：若浮起 / 气泡场景增多，再在 `InkMotion` 补 `bubbleSpring()` 转发 `MotionSpec.BUBBLE`。
- 角色参数化：`ui/map/crossing/shell/CrossingShell.kt:1722` `role.dampingRatio/role.stiffness`；skin spec 参数化：`ui2/skin/compose/SkinSwitcher.kt:44`；emptystate spec：`ui2/emptystate/StateBlockMotion.kt:66/69`——已是单源参数化，不裸填。
- 纯编排时长（不属六档语义，不动）：骨架 shimmer / 斜光带周期（`CardBase.kt:147`、`BookshelfScreen.kt:1181`、各 `*Skeleton.kt`、`SkeletonShimmer.kt`）、粒子 / 粉尘长循环（`GoldParticleField.kt:39` 16s、`ShelfDustField.kt:134`、`BookshelfScreen.kt:953` 600ms Restart）、长周期淡入（`AboutInkActivity.kt:112` 14s、`WaitOverlay.kt:78` 1s）、进场 / 退场 mask 与 dismiss 200ms 段（`InkHalfSheet.kt:123/128` maskEasing、`BookCard.kt:112`、`CardTextFit.kt:198`、`PersonPopCard.kt:50`）、spec.motion.durationMedium 系列（Storage / DataStore / FirstRun / 各 Skeleton）、`SkinProvider.kt:30` 皮肤切换时长、`InkBubble.kt:154`、`SearchInputBar.kt:63`、`ShellBottomBar.kt:105`、`InkExploreScreen.kt:1087`、`AssociationImportHost.kt:85`、`InkExplosion.kt:274` 粒子编排、`DetailMotion/SourceMotion/ReaderMotion` 骨架进出、`StatsMotion.kt:27/29` 错峰延迟、`ReadingToolbar.kt:42/46`。

## 三、二阶影响推演

- 背景副本成本：`BackdropFrostPanel` 的 `backdrop` 槽在采样层组合一份；若调用方在面板之外又绘了同一背板装饰，树内同一份装饰会出现两份（槽内副本 + 槽外原层）。静态装饰（色条 / 渐变 / 静态图）成本可忽略；图片背景复制一份会翻倍栅格化，大图背板不应走该槽，仍由调用方半透叠层兜底。
- 前景锐度：`FrostPanel` 拆层后，前景 `Box` 叠在 wash 层之上；命中测试按顶层 Box 矩形，与旧结构一致，不挡点击区。两层同尺寸 matchParentSize，无位移 / 缩放差。
- 模糊对象修正后视觉变化：旧 surface 路径在 API 31+ 会把面板自身 wash 与子内容一起轻度磨软；拆层后面板文字边缘恢复锐利，wash 层自身无内容可糊，视觉上模糊感主要由半透叠层 + 颗粒承担——真机背板柔化感弱于真 backdrop，这是近似路径的固有取舍，已在 KDoc 与回执写明。
- 弹簧迁移的一致性风险：按压档从 0.55 系列欠阻尼提到 0.85 近临界阻尼，可见 overshoot 变小；偏爱明显弹跳的印章 / 气泡场景不得套 press 档，应走 `liftSpring` 或合同 BUBBLE。半屏档统一到 0.72/320 后，Chrono Dock 的 0.34/380 高频抖动被收敛；若真机贴底回弹不足，先调 `sheetSpring` 档位 token，不在站点裸填。
- 架构：磨砂实现仍只有 material 一处公共入口；`CardGlass` / `InkFrost` 保留各自域半径口径（8dp / 18dp），不强行合并；`BackdropFrostPanel` 是第二个入口，职责是显式背板采样，与 surface 修饰互补。
- 认知成本：新接手者按 KDoc 选用表入件——需要背板柔化透出用 `BackdropFrostPanel`（自带 backdrop 槽），普通悬浮面用 `FrostPanel` / `frostGlass`，卡片面用 `cardGlass`，阅读页气泡用 `frostedSurface`。

## 四、帧说明（`EffectClosureSnapshotPartA.kt`）

- `frostCardOverStripes`：竖条背板上 `FrostPanel` 200×110 卡片帧；面板之下透出竖条，不允许整块不透明盖住。
- `frostPanelBackdropCopy`：`BackdropFrostPanel` 居中 220×140，backdrop 槽铺竖条；采样层在面板形状内，前景「背板磨砂」文字独立图层。
- `frostFullscreenSurface`：`BackdropFrostPanel` 满幅，backdrop 槽铺满整面，内容居中。
- `pressSpringMiddleFrame` / `revealSpringMiddleFrame` / `sheetSpringMiddleFrame`：三档弹簧按欠阻尼二阶解析解取 t=0.5 中段值，并列起点 / 中段 / 落点三态；断言中段严格落在 (0.02, 0.98)，证明存在中间态而非首尾硬切。
- 帧装配纯离屏：不起 ViewModel / Room / 网络 / 路由 / Context，无交互回调；弹簧中段为测试侧估算，生产曲线以 Compose 运行时求值为准。

## 五、纪律自证

- 禁本地编译：未跑 `gradlew` / `gradle` / `javac` / `kotlinc`；编译只走云端 CI。
- 未做历史操作：无 checkout / worktree / merge / reset / `rm`（建树流程的 `rm -f` 仅作用于临时索引文件 `idx-EF`，不删工作树与历史）。
- 引用边界：未动 `refs/heads/main`，未 push；未改 dialog / list / screen 结构与既有测试断言；未碰排版引擎、3D 地形、位图资源。
- 护栏口径：新增 main 代码无 8 位 hex 色值、无 `MaterialTheme` 引用；色值全部回既有 token 单源；快照帧内竖条配色回 `ComponentTokens`。
- 单树口径：`GIT_INDEX_FILE=docs/研究/接线/工作区/idx-EF` → `read-tree main` → 基线树与 `main^{tree}` 比对一致 → 逐件 `hash-object -w` + `update-index --add --cacheinfo` → `write-tree` → `commit-tree $TREE -p main`（单父）→ `update-ref refs/heads/integ/EF`。
- 路径自证：新树相对 main 的 `diff --name-only` 应仅列本批六件；建树脚本与暂存件留在 `docs/研究/接线/工作区/EF-stage/`（临时产物，不进交付树）。
