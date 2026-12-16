# wip/SHELFVIS 书架页视觉偏差收口 · 交付报告

- 基线 HEAD：`62ea04d24`（wip/SPINE 收口提交「清理脊宽死字段与 spineGild 死件」）
- 分支：`wip/SHELFVIS`（唯一一次 `git push origin HEAD:wip/SHELFVIS`）
- 本地编译 / 单测：**未执行**（R1 禁本地编译，不跑 gradlew/gradle/javac/kotlinc，单测本地也不跑）；CI 绿红与单测全绿状态**未复核**，本报告不写「编译通过」。

---

## 一、S-10 五条逐条核对结论（基线 62ea04d24）

核对口径：先读 `docs/落文-规格切片/切片-10-书架页.md`、`切片-25-卡片设计规格.md` 原文，再对 HEAD 源码逐行回源；只修仍成立的偏差，已合规项不重写。

### ① 作者行色 —— 留人工裁，本次未改（任务口径：只核不动）

- 摸排 S-10 原记：`ShelfBookCard.kt:521` 取石青 `#3A6B66`，切片写云灰 11sp。
- DOCALIGN 回写：切片-10 作者行口径已裁定为**石青 11sp**（裁定 §二.2，`ComponentPalette.STONE_BLUE = 0xFF3A6B66`），原文「云灰色 11sp」为旧口径存证，不再作比对基准。
- HEAD 实测：
  - `app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfBookCard.kt:526` `color = ShelfTokens.textTertiary`（云灰 `#9B9687`，`ShelfTokensTest.kt:23` 冻结）；
  - `ShelfTokens.kt` 未定义 `stoneBlue` 别名；`ShelfBookCard.kt` 未导入 `ComponentTokens.stoneBlue`；
  - 字号 `:527` `ShelfParams.AUTHOR_FONT_SIZE_SP = 11.0`（`ShelfParams.kt:61`），**字号 11sp 合规**。
- 冲突点：HEAD 作者色=云灰，与裁定石青 `STONE_BLUE` 不一致。按任务①「只核不动」与 R10「规格值与现有实现冲突记偏差留人裁，不静改」，本单**不改作者色**，列未闭合项待裁。

### ② 书脊书名 22sp Bold —— HEAD 已合规，无需改码

- 规格原文：切片-10:8「竖排书名 22sp 墨色加粗」；切片-25:19「书名竖排 22sp 墨色 Bold」。
- HEAD 回源：
  - `ui2/shelfpage/view/ShelfSpine.kt:109` `fontSize = ShelfSpineTokens.TITLE_SP.toFloat().sp`；`:110` `fontWeight = if (ShelfSpineTokens.TITLE_BOLD) FontWeight.Bold else FontWeight.Normal`；
  - `ui2/shelfpage/state/ShelfSpineTokens.kt:32` `TITLE_SP = ShelfParams.TITLE_SP_TWO_COL`；`:35` `TITLE_BOLD = ShelfParams.TITLE_BOLD`；
  - `components/ShelfParams.kt:46` `TITLE_SP_TWO_COL = 22.0`；`:55` `TITLE_BOLD = true`。
- 结论：书脊书名已是 22sp / Bold / 墨色（`titleColor = ComponentPalette.TEXT_PRIMARY`，`ShelfSpineTokens.kt:69`）。本单补规格字面量冻结守卫（22.0 / true）。

### ③ 书脊高 0.42 屏高 —— HEAD 已合规，无需改码

- 规格原文：切片-25:20「宽=屏宽×0.28，高=屏高×0.42」。
- HEAD 回源：
  - `ShelfSpine.kt:55` `spineHeightDp = ShelfSpineTokens.spineHeightDp(configuration.screenHeightDp)`；`:56` 脊宽走 `spineWidthDp(screenWidthDp)`；
  - `ShelfSpineTokens.kt:46` `SPINE_HEIGHT_SCREEN_RATIO = 0.42f`；`:49` `SPINE_WIDTH_SCREEN_RATIO = 0.28f`；`:86-89` `spineHeightDp` 纯函数四舍五入，屏高 ≤0 回落 0，不抛异常、不出负高。
- 全域复核：`ui/main/bookshelf/`、`ui2/shelfpage/` 下**无 `140.dp` / 固定脊高残留**（grep 无命中）。
- 结论：脊高已按屏高动态 0.42 系数，非固定 140dp。本单补 0.42 系数单源守卫。

### ④ 金点 / 进度竖线 —— 书脊分支 HEAD 已合规；主卡缺角落金点记观察项

- 规格原文：切片-25:19「右侧朱砂进度竖线 2dp（已读朱砂/未读云灰）；右下角落文金点 6dp」。
- 书脊分支 HEAD 回源（`ShelfSpine.kt`）：
  - 进度竖线 `:72-92`：`CenterEnd` 内缘，云灰轨道 `:79` `trackColor` 贯穿，已读朱砂段 `:88` `progressColor` 按 `book.progress` 高度填充，线宽 `:76` `PROGRESS_LINE_WIDTH_DP`（`ShelfSpineTokens.kt:41` → `ShelfParams.PROGRESS_LINE_WIDTH_DP = 2.0`，`ShelfParams.kt:80`）；
  - 上下金点 `:103` / `:117` `SpineGoldDot()`；`:127` 直径 `GOLD_DOT_DIAMETER_DP`（`ShelfSpineTokens.kt:55` = 6f）；`:129` 色 `goldDotColor = ComponentPalette.BRAND_GOLD`（`ShelfSpineTokens.kt:78`）。
- 主卡片 `ShelfBookCard.kt`：进度竖线 `:493-505`（云灰轨道 + 朱砂已读段）已在；**无 6dp 角落金点**，`brandGold` 仅用于 `:592` 宣纸颗粒淡金底纹环。主卡金点缺口列观察项，未在本单补（见未闭合项 2）。

### ⑤ 整屏走 CardBase —— 未迁移，改动面过大，只记录

- HEAD 复核：书架域（`ui/main/bookshelf/`、`ui2/shelfpage/`）**无任何 `CardBase` 引用**（grep 空命中）。
- `ui/card/CardBase.kt:1-6` 为视觉面冻结参考件，交互五态语义已下沉 `core` `CardHostContract`；整屏迁移需同时改 `BookshelfScreen` 栅格、`ShelfBookCard` 主卡、`ShelfSpine` 书脊双路径，改动面与回归面大。按任务「走 CardBase 若改动面太大就只记录说明原因」，本单**不迁移**，列未闭合项 3。

---

## 二、改动文件清单与 file:line

本单**未改任何生产源码**；仅在既有 JVM 测试类追加守卫断言（+87 行，0 删除）。

| 文件 | 改动 | 说明 |
|---|---|---|
| `app/src/test/java/io/legado/app/ui2/shelfpage/ShelfSpineTokensTest.kt` | +87 行 / 6 个新 `@Test` | 规格字面量冻结 + 源码引用守卫 + 0.42 单源 + 方法名禁字符 |

新增守卫用例：

1. `spine title spec is twenty two sp bold`：`TITLE_SP == 22.0`、`TITLE_BOLD == true`（切片-10:8 / 切片-25:19）。
2. `spine geometry spec matches screen ratios and gold dot`：脊高 0.42f、脊宽 0.28f、线宽 2.0、金点 6f、留白 4f。
3. `spine view references gold dot and progress line tokens`：源码断言 `ShelfSpine.kt` 引用 `goldDotColor / GOLD_DOT_DIAMETER_DP / progressColor / trackColor / PROGRESS_LINE_WIDTH_DP / TITLE_SP / TITLE_BOLD`。
4. `spine view has no inline color hex or fixed dimension literals`：书脊视图代码段不得内联 hex / `\d+.dp` / `\d+.sp` / `140`。
5. `height ratio zero forty two is single sourced in tokens`：`0.42f` 在 token 源码仅 1 处；视图源码不得另写 `0.42` 系数。
6. `spine function names carry no separator characters`：书脊视图 / token 源码函数名不含 `. : ; / [ ] \ < >`。

守卫路径解析沿用仓库既有约定：`File("src/main/java")` 或 `File("app/src/main/java")` 双回落（同 `SelectionIntervalGuardTest`）。

未触碰：`BookshelfScreen.kt`（EMTPYACT / SEARCHBAR 既有改动保留）、`ShelfBookCard.kt`、`ShelfTokens.kt`、`InkShelfFragment.kt`、其余既有测试与截图快照。

---

## 三、测试数

- `ShelfSpineTokensTest.kt`：合计 **31** 个 `@Test`（既有 25 + 本单新增 6）。
- 本地未跑单测（R1）；测试是否全绿由云端 CI 判定，状态**未复核**。
- 既有测试未删未改；未新增测试依赖 / 资源 / 屏幕。

---

## 四、二阶 / 三阶影响推演

### 4.1 对既有书脊单测 / 截图快照

- 本单只追加 JVM 守卫，未改既有断言、未改生产渲染；书脊分支（`ShelfScreen` / `ShelfSpine`）无截图快照。
- 既有截图快照 `BookshelfSnapshotTest`、`CoverageSnapshotPartD`、`CoverageSnapshotPartH`、`ShelfGapSnapshotPartA` 均挂 `BookshelfScreen` 主卡，本单未碰主卡与宿主，**无快照漂移风险**。

### 4.2 对书架密度 / 性能

- 未改卡片几何、列数、间距、粒子数量与列表结构；新增断言纯 JVM 读源码文件，不进运行时 Compose 节点。
- CI 单测时长增量可忽略；未引 `createAndroidComposeRule`，不抬高 androidTest 闸负载。

### 4.3 对 SPINE 宿主未换壳的兼容性

- `InkShelfFragment.kt:153` 仍挂旧 `BookshelfScreen`；`ShelfScreen` / `ShelfSpine` 目前仅由 `ShelfPreview` 样例驱动（承 SPINE 回执遗留 1）。
- 本单未动宿主、未改 `ShelfSpine` / `ShelfScreen` / `ShelfSpineTokens` 公开签名与纯函数口径；后续把真实 Room 书卷流映射成 `RawSpineEntry` 喂生产者的接线，不受本单影响。

### 4.4 维护成本与反例排查

- 书脊字号 / 字重 / 线宽 / 占比 / 金点尺寸 / 色值仍单源在 `ShelfSpineTokens`，调参只改一处；守卫把「22sp Bold / 0.42 / 6dp / 2dp」与源码引用关系钉死，防后续漂移回 13sp / 140dp / 私有色值。
- 反例：若书脊与主卡并排同屏，二者进度线同为朱砂 `TEXT_ACCENT`、轨道同为云灰 `TEXT_TERTIARY`，层级一致；书脊未造私有色板覆盖主卡档位。

---

## 五、未闭合项 / 遗留

1. **作者色冲突待裁**：HEAD `ShelfBookCard.kt:526` 取 `textTertiary`（云灰 #9B9687），裁定 §二.2 / 切片-25:19 为石青 `STONE_BLUE #3A6B66`。需人工裁定后，单改 token 转发（`ShelfTokens` 增石青别名或直转 `ComponentTokens.stoneBlue`），不在本单静改。
2. **主卡缺角落金点 6dp**：`ShelfBookCard` 主卡无切片-25:19 的右下角金点；待旧宿主壳迁移时连同 CardBase 一起评估补。
3. **整屏未走 CardBase**：双路径迁移面大，待壳迁移单按 `core` `CardHostContract` 评估。
4. **宿主接线未落地**：Room 书卷流 → `RawSpineEntry` 映射仍在 Fragment / ViewModel 侧，书脊分支尚未接真实数据流。
5. **CI 结论未知**：本地未编译、未跑单测（R1）；云端 CI 绿红与单测全绿待判定，本单不预写「通过」。

---

## 六、推送对账（push 后回填）

- 本地 HEAD：待提交后回填。
- 推送前 `git ls-remote origin wip/SHELFVIS`：对账记录回填。
- 推送命令：`git push origin HEAD:wip/SHELFVIS`（唯一一次 push）。
- 推送后 `git ls-remote origin wip/SHELFVIS`：远端 sha 对账回填。
- 未执行：`git reset --hard/--mixed`、未动主仓 index、未建删其他 worktree、未碰 `scratch/wt-*` 其他槽位。
