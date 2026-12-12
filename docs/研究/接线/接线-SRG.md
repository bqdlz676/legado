# 接线 SRG：搜索浮层 SR 缺口 7 项补齐（规格对照 → 实现 → 帧验证闭环）

## 概览

- 开工锚定：`git rev-parse main` 实测 = `16f52a82a41eb9deb6a83da0f768ea17ac1797d6`（派单提示的 `3352072f3` 为 SR 父提交锚点；开工时 main 已前进一个 ST:B3 提交，以实测为准）。
- 交付引用：`refs/heads/integ/SRG`；单树并入口径：`commit-tree -p main`（只给一个父）。
- 基线：main 树上 SR 已修 4 处（结果行高 56dp、标题 14sp、命中暖金 30% 底、卡片浮入 250ms）；本批只补 SR 台账 G-1～G-7 七项缺口，不回退 SR 任何既有能力。
- 未碰边界：`BookshelfScreen.kt` 宿主浮层、`ShelfSearch.kt` 状态机注册表、`ui/components/`、`ui/card/`、阅读排版引擎；既有测试期望 / 断言未改，未加 `@Ignore`，未删测试。

---

## 一、七项缺口逐条（名 / 规格原文 / 实现 / 帧名）

### G-1 空态放大镜 + 副行

- **规格原文**
  - R-V-1474：「构图：浮层下半部居中一枚 48dp 线性放大镜（`CardTokens.cloudGray`），下方 `type_14` 「无匹配结果」文案位 + `type_12` 建议位（列出可改的检索条件占位）。」
  - R-S-186：「搜索页组件：输入框组件（默认/聚焦/有结果/无结果）、空状态：云灰小字"搜书名、作者、或正文中的任意一句"。」
  - R-S-556：「输入框下方一行字（云灰 12sp）："搜书名、作者、或正文中的任意一句"。」
- **实现**：`SearchFallbackBody` 重构为「48dp 云灰描边放大镜（圆环 + 斜柄；离线态外圈古铜环、失败态镜柄端朱砂点）→ `EMPTY_TITLE`「无匹配结果」14sp 墨色 → 副行 `message`（空回落 `HINT_GUIDE`）12sp 云灰」。token 新增 `EMPTY_TITLE = "无匹配结果"`；不再只有一句「无结果」。
- **帧名**：`emptyStateMagnifier`（`SearchGapSnapshotPartA`）。

### G-2 六行骨架屏

- **规格原文**
  - R-V-1476：「结果区 6 行骨架，每行左侧 24dp 图标位 + 两条文字条（60%、40% 宽），色 `CardTokens.skeletonShade`。」
  - R-V-167（三态覆盖矩阵 U8）：「无结果给建议位、6 行骨架、提示条不遮输入框」。
- **实现**：新增 `SearchSkeletonList`：6 行循环；每行 24dp 图标位 + 60% 长条 / 40% 短条；底色 `SKELETON_SHADE`（同 `CardTokens.skeletonShade` 云灰 15% 透纸白）；行高取 56dp 下限，与结果条同高，加载完不跳帧；骨架块圆角取 `r_8`。
- **帧名**：`skeletonListSixRows`。
- **宿主接线备注**：现役宿主 LOADING 分区仍挂 `SearchLoadingDots`（SR 台账 G-2 既定：宿主批次再切骨架，避免无宿主死件）；构件与帧已备，回填只改 `BookshelfScreen` 浮层分支一行。

### G-3 顶部 40dp 提示条

- **规格原文**
  - R-V-1477：「浮层顶部 40dp 提示条：底 `CardTokens.shadowPressed`，字 `CardTokens.cinnabar`，`type_12`；条右端 48dp 触控位留给功能层。」
- **实现**：新增 `SearchTipBar`：40dp 高；底 `TIP_BAR_BG`（同 `CardTokens.shadowPressed`，朱砂 30% 透底 rgba(194,59,46,.3)）；字 `TEXT_ACCENT`（朱砂）12sp；右端 48dp 触控位——有动作挂点击，无动作留白槽位，不压文字。`message` 由宿主按场景注入；规格未固定提示文案，未在构件内造死文案。
- **帧名**：`tipBar40dp`。
- **宿主接线备注**：同 G-2，横幅层归属宿主批次回填；构件与帧已备。

### G-4 2.0x 大字体 72dp

- **规格原文**
  - R-V-247：「U8 搜索浮层：2.0x 下结果行高从 56dp 提到 72dp，上下文字两行折一行。」
  - R-V-248：「U9 字体系统：字阶全档同步放大，字族不变；子集体积不随缩放变。」
- **实现**：token 新增 `RESULT_ROW_MIN_HEIGHT_LARGE = 72.dp`、`RESULT_TITLE_FONT_SIZE_SP_LARGE = 18`；`SearchResultList` 读 `LocalDensity.current.fontScale`，`>= 2.0f` 落 72dp / 18sp 大字体档，1x 档仍 56dp / 14sp——行高按字体缩放因子分档，不是死 56dp。快照覆盖缝 `largeFont: Boolean? = null`：null 走运行期字体缩放，传 `true` 直接拍大字体档帧，不依赖设备字体缩放配置。
- **帧名**：`largeFontRow72dp`。

### G-5 高亮底 4dp 圆角（drawBehind）

- **规格原文**
  - R-V-1473：「命中高亮：同字号，底色 `CardTokens.warmGold` 的 30% 透明，圆角 `CardTokens.tagRadius`。」
  - R-V-1486：「高亮底 ｜ 定值：`CardTokens.warmGold` @30% ｜ 溯源：切片-03:279。」
- **实现**：`SpanStyle` 去掉整段 `background`（`background` 不能只圆底色、会带整行方块）；条目 `onTextLayout` 取文本布局，`drawBehind` 按命中段逐字符 bounds 求并集，画 4dp（`tagRadius`）圆角暖金 30% 底（`COLOR_GLOW`）；未命中段保持墨色，命中字朱砂不变。
- **帧名**：`highlightRoundedBg`。

### G-6 `r_8` / `r_12` 圆角成员

- **规格原文**
  - R-V-106：「圆角 `r_4/r_8/r_12/r_16/r_20` ｜ 现状：代码只有 `tagRadius`(4)／`cardRadius`(16)／`buttonRadius`(20)，无 8dp 与 12dp 成员」。
  - R-V-1468：「输入框高 48dp（`tokens.touch.tap_min`），圆角 `tokens.radius.r_12`，内边距 `sp_12`。」
- **实现**：`SearchTokens` 补 `r_8 = 8.dp`、`r_12 = 12.dp`；输入框轮廓与 `InputCanvas` 圆角改取 `r_12`；骨架块圆角取 `r_8`。
- **帧名**：`inputBarRadius12`（r_12）；`skeletonListSixRows`（r_8）。

### G-7 SearchInputBar 内边距

- **规格原文**
  - R-V-1468：「输入框高 48dp（`tokens.touch.tap_min`），圆角 `tokens.radius.r_12`，内边距 `sp_12`。」
- **实现**：token 新增 `INPUT_CONTENT_PADDING = 12.dp`；输入框内容行左右 `padding(horizontal = 12dp)`；放大镜左侧槽位保留，文字与清除叉不贴边。
- **帧名**：`inputBarContentPadding12`。

---

## 二、改动文件清单

- `app/src/main/java/io/legado/app/ui/main/search/SearchTokens.kt`：补 `r_8` / `r_12`、大字体档行高 / 字号、输入框内边距、提示条几何、骨架屏几何与底色、`EMPTY_TITLE` 文案。
- `app/src/main/java/io/legado/app/ui/main/search/SearchFallback.kt`：空态放大镜线稿 + 主 / 副行重构；新增 `SearchSkeletonList`、`SearchTipBar`。
- `app/src/main/java/io/legado/app/ui/main/search/SearchResultList.kt`：大字体档分档；命中段圆角暖金底改 `drawBehind` 布局测量绘制。
- `app/src/main/java/io/legado/app/ui/main/search/SearchInputBar.kt`：圆角取 `r_12`；内容左右内边距 12dp。
- `screenshot/src/test/java/io/legado/app/ci/screenshot/SearchGapSnapshotPartA.kt`：新增 7 帧（G-1～G-7 逐项出帧）。

---

## 三、二阶 / 三阶影响推演

1. **高亮底色绘制路径**：底色由 `SpanStyle.background` 改为 `drawBehind` 布局测量；首帧 `onTextLayout` 回调前暂无底色，布局回调后即绘，不闪烁不叠块；`SearchHighlight` 切分纯函数未动，查询为空整段墨色、无底色泄漏。
2. **大字体档**：只抬行高（56→72dp）与标题字号（14→18sp），副行 12sp 不变；「两行折一行」的换行收口属宿主排版策略，本批不改行数约束。1x 档几何 / 字号与 SR 后 main 完全一致，现役宿主零感知。
3. **骨架 / 提示条为纯新增构件**：未替换现役 `SearchLoadingDots`；宿主、注册表、状态机不感知。`SearchLoadingDots` 保留给现役宿主与注册表，不删（避免孤儿引用与回潮）。
4. **圆角成员**：`r_8` / `r_12` 入 `SearchTokens` 本地副本，与 `CardTokens` 的 `tagRadius 4 / cardRadius 16 / buttonRadius 20` 同值族；D23 单源收口时再并到组件 palette，本批不另造第二套色值 / 圆角真值。
5. **输入框内边距**：右内边距由原 16dp 槽位改为 12dp padding；清除叉距边 12dp，放大镜 22dp 中心槽位不变，单行输入不被挤压；引导小字 12sp 云灰口径未变。
6. **契约面**：本批未新增主源码文件（新构件落在既有 `SearchFallback.kt` 内）；`SearchContractTest` 扫描清单无需扩列；新增 hex 字面量只出现在 `SearchTokens.kt`，其余构件颜色只取 token。

---

## 四、纪律自证

- **本地编译禁令**：未执行 `gradlew` / `gradle` / `javac` / `kotlinc`；编译与单测结果以云端 CI 为准。
- **仓库操作禁令**：未 checkout / worktree / merge / reset / 仓库内 `rm`（`rm -f` 仅限按口径清临时索引 `idx-SRG`）；未动 `refs/heads/main`；未 push 远端。
- **批次边界**：未碰 `BookshelfScreen.kt`、`ShelfSearch.kt` 注册表、`ui/components/`、`ui/components/list/`、`ui/components/dialog/`、`ui/card/`；未改既有测试期望、未放宽断言、未加 `@Ignore`、未删测试；`build.gradle` / 截图模块配置未改。
- **排版引擎**：未改 Legado 文本解析、分章、分页、文字渲染与翻页逻辑。
- **色值收口**：新增 hex 仅 `SearchTokens.kt`（`SKELETON_SHADE` 0x269B9687、`TIP_BAR_BG` 0x4DC23B2E）；其余构件只引用 token，搜索目录无第二份独立色值。
- **索引组装口径**：`GIT_INDEX_FILE=docs/研究/接线/工作区/idx-SRG` → `rm -f` 索引 → `git read-tree main` → 改动 / 新增件 `git hash-object -w` 后 `update-index --add --cacheinfo 100644,<blob>,<path>` → `git write-tree` → `git commit-tree $T -p main -m "..."`（单父）→ `git update-ref refs/heads/integ/SRG $C`。
- **复扫命令**：`git -c core.quotePath=false diff --name-only main refs/heads/integ/SRG`。
