# 接线-S1G · 书架 8 项「规格有要求、代码没实现」缺口补齐闭环

> 承接：S1 回执 §5 列 9 项缺实现；5.9「导入墨爆粒子」已由 E1 单完成（`ui/components/effect/InkExplosion.kt` 已接 `shelfOnImport`），本批补齐其余 8 项。
> 口径：每项先做现状判别（已有部分实现但没接上 / 完全没有），再回源规格原文，再落实现与快照帧；本批不砍既有入口，不改排版引擎。

## 〇、锚点与范围

- main 锚点：开工实测 `git rev-parse main`；交付时以 `commit-tree -p main` 单父挂在交付时刻 main 上。开工期观测到 main 自 `f1d1702e4` → `faf182a72` → `173be494756` 前移，前移提交只新增 reader/map 域快照测试，与本批 8 个被改路径无重叠（已逐路径核对 `git diff --name-only`）。
- 规格源：`docs/研究/规格需求/需求-视觉族.md`、`docs/研究/规格需求/需求-切片族.md`。
- 主源落点：`app/src/main/java/io/legado/app/ui/main/bookshelf/`、`app/src/main/java/io/legado/app/ui/card/EmptyStateCard.kt`、`app/src/main/java/io/legado/app/ui/components/ShelfParams.kt`。
- 帧：`screenshot/src/test/java/io/legado/app/ci/screenshot/ShelfGapSnapshotPartA.kt`，8 帧，每项至少一帧；帧内状态由 `seedPressed / seedHovered / seedOpening / authorHiddenOverride` 播种位钉在确定可视态，不起数据库订阅、不跳转、不读偏好。
- 纪律：禁本地编译（未跑 gradlew/gradle/javac/kotlinc）；未 checkout/worktree/merge/reset/rm；未动 main、未 push；未改排版引擎。

## 一、8 项逐条对账

### 1. 导出批注集菜单（含置顶 / 删除行）

- 现状判定：**完全没有新行**。`ShelfCardActionSheet` 开工时仅「生成书摘卡 / 换源对比」两行；宿主 `InkShelfFragment` 无批注集导出链。
- 规格原文：
  - R-S-934（切片族:1012）：「书籍卡片：宽=屏宽×0.28，高=屏高×0.42；悬浮 `cameraDistance` 前倾 5°，点击加深到 8°；右滑删除＝碎成 8-12 粒碎墨散开 200ms；长按菜单＝置顶/导出批注/删除（竖排三行）。」
  - R-S-1412（切片族:1499）：「导出批注集触发：书架上长按一本书 → 弹出菜单里多一行『导出批注集』。或读完最后一章自动弹 toast 问要不要导。」
- 实现：
  - `ShelfCardActionSheet.kt` 签名补 `onPinBook / onExportAnnotations / onDeleteBook`；行序：置顶 → 导出批注集 → 生成书摘卡 → 换源对比 → 删除（删除走 `InkButtonVariant.GHOST` 次按钮档）。
  - `BookshelfScreen.kt` 顶层补 `onPinBook / onExportAnnotations` 默认空回调；动作菜单条目接宿主后先关菜单。
  - `InkShelfFragment.kt`：`pinBook` 落库（`bookDao.updateOrder(bookUrl, minOrder - 1)`，IO 协程，失败 toast 不静默）；`exportAnnotations` 收集划线 / 书签 / 心得批注。
  - 新建 `AnnotationSetExporter.kt`：三类条目拼装 Markdown → API29+ MediaStore 落 `Download/落文批注集/*.md`，低版本公共目录不可写退应用私有目录；`ACTION_SEND` 分享；空集或落盘失败回落剪贴板纯文本，不伪造成功。
- 帧：`shelfExportMenu`（动作半屏在场态，置顶 / 导出批注集 / 删除三行可见）。

### 2. 点进满屏飞入 + 正文浮现

- 现状判定：**部分实现但没接满**。开工时 `openProgress` 仅 +0.15 放大 + 标题字粒；满屏放大倍率上限、正文浮现层未做。
- 规格原文：R-S-520（切片族:556）：「点进卡片：卡片朝你飞来放大到满屏 → 书名字散成粒子 → 正文从粒子中浮现」。
- 实现：
  - 飞行动效 `openProgress` 弹簧改 `InkMotion.pageSpring(reduceMotion)`（不再 tween 瞬切）；倍率走纯函数 `ShelfParams.flyInScale(progress)`，进度 1.0 时上限 1.85，夹紧在 `[1, 上限]`。
  - 后段 `bodyEmergence = (openProgress*2 - 1).coerceIn(0,1)`：章节标题 + 4 条骨架线随字粒散尽淡入；真正文由阅读页进场链接管，卡片层不抄排版引擎。
  - 播种位 `seedOpening`：快照帧钉在行程中段（0.55），生产路径恒 false。
- 帧：`shelfOpenFlyIn`（飞来满屏中段，字粒散开 + 正文骨架浮现层）。

### 3. hover 悬浮档

- 现状判定：**完全没接线**。开工时卡片无 `hoverable` / 指针状态。
- 规格原文：R-V-031（视觉族:47）：「悬浮（Hover，仅指针设备）：抬升 `CardTokens.hoverLift`，阴影换 `shadowHover`。」
- 实现：
  - 卡片共用 `MutableInteractionSource`，`Modifier.hoverable(interactionSource)` + `collectIsHoveredAsState()`；态优先级 按下 > 悬浮 > 常态。
  - 悬浮阴影换 `shadowHover` 20dp，抬升 `hoverLift` 2dp（`hoverLiftPx` 上移），倾角取悬浮 5°。
  - 平台判别：Android 触屏不触发 hover，仅鼠标 / 触控笔等指针设备产生事件；触摸路径行为不变。`pointerHoverIcon` 未接（规格未要求指针图标）。
- 帧：`shelfHoverLift`（指针悬浮态，阴影换 hover 档并抬升）。

### 4. 字号缩放档位

- 现状判定：**完全没有档位降级**。开工时栅格列数只随屏宽，不随系统字号。
- 规格原文：
  - R-V-239（视觉族:282）：「1.3x：栅格列数减一档（书架三列→两列，发现页单列不变但卡片内边距不缩）；文本行数上限加一（R-06）；导航文字保留；卡片内"辅助一行"保留。」
  - R-V-240（视觉族:283）：「2.0x：书架降为单列且封面缩小到宽 40%；底部导航**只留图标**、文字隐藏（触控区仍是 48dp 高）；卡片内所有辅助行折叠进详情……」
  - R-V-243（视觉族:286）：「U4 书架：三列→两列→单列；书名单行→双行→三行（按 R-06）；作者名 2.0x 下隐藏（信息优先级最低）。」
- 实现：
  - 纯函数 `ShelfParams.shelfColumnCount(fontScale, screenWidthDp)`：≥2.0x 单列；1.3x–2.0x 两列；<1.3x 回落屏宽档（≥360dp 三列 / 否则两列）；fontScale 为 NaN 回落 1.0。
  - `ShelfParams.authorRowHidden(fontScale)`：2.0x 折叠作者行，只留章节行；卡片 `authorHiddenOverride` 仅供快照播种，生产读密度 fontScale。
  - 口径说明：本批落地的是「系统字号三档降级」（基准 / 1.3x / 2.0x），不是卡片文字号三/五档；R-V-240 的封面缩 40%、导航只留图标属阅读域 / 导航域，不在书架本批范围。
- 帧：`shelfHighScaleTier`（2.0x 高档外观，作者名折叠、只留章节行）。

### 5. 空态书脊线稿

- 现状判定：**造型不符**。共享 `EmptyStateCard` 空架变体开工时是 32dp 实心暖金点；规格要 96dp 书脊轮廓线稿。
- 规格原文：
  - R-V-1390（视觉族:1552）：「构图：纸白底，中央书脊线稿（线宽 1.5px，圆角端点，暗铜 `CardTokens.warmGold` 的 60% 透明版本），下方 `type_16` 文案位 + `type_12` 次级文案位 + 一个 48dp 高的主按钮（圆角 `CardTokens.buttonRadius`，底 `CardTokens.cinnabar`，字 `CardTokens.cardPaper`）。」
  - R-V-1325（视觉族:1478）：「内容区居中，构图块宽 = 屏宽 × 0.6；书脊线稿高 96dp，与标题间距 `sp_24`；按钮高 48dp，距正文 `sp_24`。」
- 实现：`EmptyStateCard.kt` EmptyShelf 变体把金点替换为私有 `SpineArt()`：18dp × 96dp 圆角竖长矩形描边，1.5dp 暖金 60% 透明、圆头端点，不填充、不写字。
- 规格冲突登记（不擅裁）：R-V-1336（视觉族:1489）另写「书脊线稿 ｜ 定值：1.5px `CardTokens.cloudGray`（装饰，不承载文字）」，与 R-V-1390 的 warmGold 60% 色值打架。本批取 U4 书架页口径（R-V-1390 暖金 60%），云灰口径留待规格回填裁决。
- 帧：`shelfSpineEmpty`（空架书脊线稿 96dp 轮廓，非文字提示）。

### 6. 离线次按钮

- 现状判定：**完全没有**。开工时 Offline 变体无按钮；规格要主按钮降级为文字次按钮（重试）。
- 规格原文：
  - R-V-1329（视觉族:1482）：「离线空架：同一构图，只把文案位换成离线语义，主按钮改为次按钮（重试为文字按钮），构图块位置与尺寸不变。」
  - R-V-1327（视觉族:1480）：「按钮：底 `CardTokens.cinnabar`，字 `CardTokens.cardPaper`；次按钮为文字按钮，字 `ComponentPalette.TEXT_SECONDARY`。」
- 实现：
  - 宿主层新增 `ShelfSecondaryTextButton`：透明底、二级灰字、不描边不填充，`rememberInkGesture(enabled = true)` 接回调。
  - `EmptyShelf` 离线分支在卡片下方挂该次按钮「重试」，回调即 `onRetry`（刷新书架）。
  - 边界：契约 `OFFLINE.eventsAllowed=false`，卡片内自绘按钮会被手势闸判 inert；因此重试按钮挂宿主层渲染，不走卡片契约闸（二阶影响见 §三）。
- 帧：`shelfOfflineSecondary`（离线空架，重试文字次按钮宿主层可见）。

### 7. 点击前倾 8°

- 现状判定：**部分实现、档位不对**。开工时按下前倾与悬浮同为 5°，未加深到 8°。
- 规格原文：R-S-934（切片族:1012）：「悬浮 `cameraDistance` 前倾 5°，点击加深到 8°」。
- 实现：
  - `ShelfTokens.TILT_PRESSED_DEG = 8f`；`ShelfParams.CARD_TILT_PRESSED_DEGREES = 8.0`（纯函数 `cardTiltPressedDegrees()` 与既有 `cardTiltDegrees()` 同口径并列）。
  - 卡片 `tiltY` 三档：按下 → 8°；悬浮 → 5°；常态 → 0°；弹簧 `InkMotion.pressSpring()` 带回弹，松开回正。
  - 倾角只作用于 `graphicsLayer` 渲染层；Compose 命中测试仍按布局矩形，不另改手势区。
- 帧：`shelfTilt8`（按压态前倾 8°）。

### 8. Mica 桌面材质

- 现状判定：**完全没有背景材质层**。开工时书架根容器为纯色 `bgPage`。
- 规格原文：R-S-1685（切片族:1787）：「窗口效果·Mica 材质：`DwmExtendFrameIntoClientArea` + `DWM_SYSTEMBACKDROP_TYPE`，用在书架页背景（透桌面壁纸）。」
- 实现：
  - 新建 `ShelfMicaBackdrop.kt`：纸白底 + `paperGrain` 种子化颗粒（强度 `MaterialTokens.PAPER_GRAIN_ALPHA`）+ 暖金 8% 磨砂染（`FROST_WASH_ALPHA`）+ 顶部白 6% 受光渐变（`FROST_SHEEN_ALPHA`），三层叠在墨粉场 / 卡片之下。
  - `BookshelfScreen.kt` 根 Box 内嵌该背景层，替换原纯色 `bgPage` 背景。
  - 平台判别：Android 无系统 backdrop 通道，本件不伪造透桌面壁纸；按 FrostMaterial 同口径做材质观感近似。真 Mica 透壁纸仅在桌面端 JNI/JNA 接 DWM 时成立，留桌面端另立任务。
- 帧：`shelfMicaBackdrop`（Mica 背景层衬在卡片下层）。

## 二、帧清单（`ShelfGapSnapshotPartA.kt`）

- `shelfExportMenu` — 项 1，动作半屏置顶 / 导出批注集 / 删除行。
- `shelfOpenFlyIn` — 项 2，飞入满屏中段 + 字粒 + 正文骨架浮现。
- `shelfHoverLift` — 项 3，悬浮抬升 + hover 阴影档。
- `shelfHighScaleTier` — 项 4，2.0x 单列折叠作者名。
- `shelfSpineEmpty` — 项 5，空架书脊线稿。
- `shelfOfflineSecondary` — 项 6，离线重试文字次按钮。
- `shelfTilt8` — 项 7，按压前倾 8°。
- `shelfMicaBackdrop` — 项 8，Mica 近似背景层。

## 三、三阶影响推演

### 相机（cameraDistance / 3D 倾斜）

- 一阶：卡片 `rotationX/rotationY` 叠加滚动速度前倾与手势前倾；点进 `scaleX/scaleY` 走 `flyInScale`；`cameraDistance = density*12f` 保持既有视差口径。
- 二阶：8° 按压倾角与滚动惯性 3.5° 上限（`SCROLL_TILT_MAX_DEG`）是两个独立档位，叠加在同一 graphicsLayer；松手分别由各自弹簧拉回，互不抢占。命中测试仍按布局矩形，倾角不导致点选错位。
- 三阶：倾角档位收口在 `ShelfTokens` / `ShelfParams`，阅读页、发现页若复用卡片应另立档位，不复用书架域常量；未来桌面端接真 DWM 材质时，背景层与相机层解耦，不改 3D 倾斜链。

### 手势（hover / press / long-press / drag）

- 一阶：hover 与 press 共用同一 `MutableInteractionSource`；`onPress` 按下、`onTap` 进书、`onLongPress` 菜单、`onHorizontalDrag` 右滑删除，四条手势链与开工一致。
- 二阶：hover 态只影响阴影 / 抬升 / 倾角，不产生可点语义；OFFLINE 契约闸下卡片内按钮 inert，离线重试按钮因此上移到宿主层，避免「看起来能点、点不动」的静默失效。新增 `onPinBook / onExportAnnotations` 回调默认空实现，既有调用方（含快照帧）不传不报错。
- 三阶：动作菜单行序变化（置顶 / 导出批注集 / 书摘卡 / 换源 / 删除）只影响书架长按入口；书摘卡预览链、换源对比链原样保留，未砍既有入口。

### 材质（Mica / Frost / 颗粒）

- 一阶：Mica 近似层三层（纸白 + 暖金磨砂染 + 受光渐变）叠在金粒场、墨粉场之下；色值 / 透明度系数全部回 `MaterialTokens` / `EasternTokens`，不在组件内联裸色值。
- 二阶：背景颗粒复用 `paperGrain` 种子化噪点，生成失败静默跳过不崩帧；磨砂染 alpha 与 FrostMaterial 同系数，避免书架页与半屏 Frost 出现两套雾感。
- 三阶：本件是移动端观感近似，不宣称拿到系统背景通道；后续桌面端接 `DwmExtendFrameIntoClientArea` / `DWM_SYSTEMBACKDROP_TYPE` 时，本近似层作为降级路径保留，不透壁纸承诺不前置。

## 四、规格冲突与未决项登记

- 书脊线稿色值：R-V-1336（cloudGray 1.5px）vs R-V-1390（warmGold 60%）。本批取 R-V-1390 U4 口径；云灰口径待规格回填裁决，未在代码内另留兼容层。
- R-V-240 中「封面缩到宽 40%、底部导航只留图标」属封面域 / 导航域，本批书架栅格与作者折叠已落地，其余档位不在 S1G 范围。
- 批注集空集：不产空文件，回落剪贴板纯文本；落盘失败（存储不可写 / 通道异常）记回执 toast，不伪造成功。

## 五、纪律自证

- 未本地编译：本批未跑 `gradlew / gradle / javac / kotlinc`，编译只走云端 CI；CI 绿红与快照帧待云端验收链路结果。
- 未执行 `checkout / worktree / merge / reset / rm`；未动 main 分支、未 push。
- 未改排版引擎：文本解析、分章、分页、文字渲染、翻页逻辑一律未触碰。
- 交付面：仅本批 8 项涉及的源文件 + 2 个新源文件 + 1 个新快照文件；未并入 HEAD 救援快照中其他本地提交（桥接卡 / 无障碍语义等跨域件不在本树 overlay 内）。
- 快照帧无空白帧：8 帧均钉在确定可视态，不依赖数据库 / 网络 / 偏好读取。
