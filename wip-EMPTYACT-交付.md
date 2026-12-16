# wip/EMPTYACT 交付报告 · 空态三变体动作 / 真实数据 / 真实计数

- 基线：`43ebc9abd8c7e6710a385e81419e880786f89b12`
- 分支：`wip/EMPTYACT`
- 工作树：`scratch/wt-emptystate`
- 编译口径：本单未跑 gradlew / gradle / javac / kotlinc（本地编译全禁）；单测实际结果待云端 CI 执行，下文状态一律标注「待 CI」。

## 一、规格锚点检索结论

### 1.1 切片-25 原文（逐字回源，未摘要）

- `docs/落文-规格切片/切片-25-卡片设计规格.md:51` —— `empty`：金点 32dp 居中 + 「还没有书」竖排 18sp 墨色 + 12sp 云灰引导 + 暖金按钮「去发现页看看」圆角 20。
- `docs/落文-规格切片/切片-25-卡片设计规格.md:52` —— `notFound`：金点淡暖金 + 三行随机推荐书名。
- `docs/落文-规格切片/切片-25-卡片设计规格.md:53` —— `offline`：极淡朱砂断环 + 「本地已有 xx 本书可离线阅读」。
- `docs/落文-规格切片/切片-25-卡片设计规格.md:68` —— 验收判据 6：三变体空态可触发且文案正确。

### 1.2 「丙-205 / 每个空态一个可点动作」条款检索记录

- 检索关键词：`丙-205`、`可点动作`、`每个空态`、`空态.*动作`、`动作.*空态`。
- 检索范围：工作树 `docs/落文-规格切片/` 全部文件；主仓 `docs/` 顶层 `*.md`；`docs/盘点/`、`docs/规则/`、`docs/规则合并/`、`docs/规则拆分/`、`docs/_inbox/`。
- 结论：**未检索到编号「丙-205」的条款原文**，因此本单不在代码注释或报告里引用该编号。相邻唯一命中：`docs/模板-UI皮肤批单-20261206.md:11`「Empty 不许空白页，要有引导文案与可点动作」，作为「空态必须给出口」的旁证口径。
- 动作口径以切片-25:51-53 与项目铁律「不允许空白态、不允许降级」为准落地。

## 二、核心需求门（硬约束 → 实现位置 → 可执行断言 → 状态）

状态说明：单测为纯 JVM 断言，编译与执行均在云端 CI；本单未本地运行，「实际结果」列待 CI 回填。

### 2.1 三变体各有一个可点动作，回调接到现有入口

| 变体 | 动作键（实现位置） | 默认文案 | 回调接到的现有入口 | 单测断言 | 状态 |
| --- | --- | --- | --- | --- | --- |
| empty / FirstRun | `EmptyAction.GoDiscover`，`app/src/main/java/io/legado/app/ui/components/EmptyStateData.kt:17`；描述符映射 `app/src/main/java/io/legado/app/ui2/emptystate/EmptyStateVariants.kt:98`；卡片 `EmptyStateCard.kt:150` | 去发现页看看 | 基线宿主 `BookshelfScreen.kt`（基线 43ebc9abd）空书架 `onAction = onImport`；variants 宿主 `DataStoreScreen.kt:231` `onAction = ::refresh`；`InkExploreScreen.kt:147,171` `onAction = onRetry` | `EmptyStateDataTest.kt:36` 首启空架动作接去发现页；`:27` 三变体动作键非空 | 待 CI |
| notFound / SearchNoResult | `EmptyAction.GoSearch`（variants）`EmptyAction.GoShelf`（卡片），`EmptyStateData.kt:20,23`；variants 映射 `EmptyStateVariants.kt:103`；卡片键 `EmptyStateCard.kt:197` | 去搜索换词 / 去书架翻翻 | 基线宿主 `SearchPageScreen.kt:124-127` NotFound 注入 `recommendations = state.hot`；基线 `BookshelfScreen.kt:1016-1018` NotFound 宿主层「清除筛选」按钮；搜索框聚焦 / 跳书架的导航落地待宿主接线轮次注入（槽位已留） | `EmptyStateDataTest.kt:41` 检索无果动作接去搜索换词；`:47` 不可用动作接重试；`:52` 默认文案与动作枚举一致 | 待 CI |
| offline / Unavailable | `EmptyAction.Retry`，`EmptyStateData.kt:26`；variants 映射 `EmptyStateVariants.kt:108`；卡片独立重试键 `EmptyStateCard.kt:229` | 重试 | 基线宿主 `BookshelfScreen.kt:1364` 离线 `onAction = onRetry`；`ShelfStates.kt:77` 与 `:92` `ShelfEvent.Retry`；`DataStoreScreen.kt:236` `onAction = ::refresh` | `EmptyStateDataTest.kt:47` 不可用动作接重试；`:60` 动作枚举四键齐全 | 待 CI |

- 槽位闸（self-hiding-child）：三侧按钮都以 `onAction != null` 同一判定 gate（`EmptyStateVariants.kt:245`、`EmptyStateCard.kt:148,195,227`）；`onAction` 为 null 时整键不落，不留空格 / 多余分隔线；点击回调直接传非空 `onAction`，不使用 no-op `{}` lambda。
- 离线重试 B17 分闸：`EmptyStateCard.kt:227-233` `standaloneInteractive = true`，经 `rememberInkGesture` 独立放行自身点击；不改契约 `OFFLINE.eventsAllowed = false` 全局语义（`EmptyStateCard.kt:256-261`）。

### 2.2 推荐与三行书名来自真实数据源，空数据走既定兜底、不伪造书名

- 生产者（真实数据源，Room 持久化）：
  - 书架书名：`data/dao/BookDao.kt:151-154` `allShelfByOrder`，书名取 `data/entities/Book.kt:55` `name`。
  - 最近阅读：`data/dao/BookDao.kt:176-181` `lastReadBookOnShelf`。
  - 历史搜索候选：`data/dao/SearchKeywordDao.kt:17-18` `flowByTime`，词条取 `data/entities/SearchKeyword.kt:15` `word`。
- 消费者 / 执行前校验：`app/src/main/java/io/legado/app/ui/components/EmptyStateData.kt:42-52` `resolveEmptyRecommendations`——`trim` → 去空白 → `distinct` → 取前三行（`EMPTY_RECOMMENDATION_LIMIT = 3`，`:30`）。
- 兜底路径：候选清洗后为空回落 `fallbackSearchGuides` 三行搜索引导（`EmptyStateData.kt:60-64`）；旧静态伪造书单「诗经·周南 / 史记·项羽本纪 / 陶渊明集」已从卡片删除（基线 `EmptyStateCard.kt:213` 原 `fallbackRecommendations` 已移除）。
- 落地位置：variants `EmptyStateVariants.kt:227-230,257-273`；卡片 `EmptyStateCard.kt:175-193`。
- 单测：`EmptyStateDataTest.kt:73` 真实候选清洗去重取前三；`:82` 空表回落三行引导；`:89` 全空白回落；`:95` 兜底不含伪造经典书名。状态：待 CI。

### 2.3 offline「本地 xx 本书」为运行时真实统计值，不写死常量

- 生产者：`data/dao/BookDao.kt:196-197` `flowShelfBookCount()`（在册册数）；`data/dao/BookDao.kt:193-194` `allBookCount` 兜底口径。册数由宿主统计后经 `localBookCount: Int?` 注入组件。
- 消费者 / 执行前校验：`EmptyStateData.kt:76-81` `offlineBookCountText`——整句注入优先；册数 `coerceAtLeast(0)` 夹取；`null` 回落无册数引导句，不出现占位「xx」与假册数。
- 落地位置：variants `EmptyStateVariants.kt:232-242`；卡片 `EmptyStateCard.kt:101,209-224`。
- 单测：`EmptyStateDataTest.kt:105` 册数取注入真实统计值（7 / 128 两档）；`:112` 宿主整句优先；`:120` 册数缺失回落无占位句（断言无数字、无「xx」）；`:129` 负值夹到 0。状态：待 CI。

### 2.4 文案 / 字号 / 间距走 token 单源

- 颜色：variants 取 `LocalSkin.current.palette`（`EmptyStateVariants.kt:167,188-192`）；卡片取 `CardTokens` 语义色。
- 字号：`CardTokens.text18 / text14 / text12`（`EmptyStateVariants.kt:211,221,267,348`；`EmptyStateCard.kt:127,139,170,187,219,283`）。
- 间距 / 圆角 / 边框：`ComponentTokens.spaceXl / spaceMd / space2Xl / borderWidth`、`CardTokens.buttonRadius`（`EmptyStateVariants.kt:199,201,258,283,336`；`EmptyStateCard.kt:178,267`）。
- 本单改动文件内无新增 inline hex（`grep 0x[0-9A-Fa-f]{6}` 零命中，可复现命令见 §五）。
- 未收口项（沿用基线 F-73 标注，未在本单扩大改动）：徽记 56/28dp、按钮内边距 20×10dp、断环 1.5dp 等 token 阶梯未覆盖档，以私有具名常量 + 注释兜底，未散内联到调用点。

### 2.5 单测钉死

- 新测试文件：`app/src/test/java/io/legado/app/ui2/emptystate/EmptyStateDataTest.kt`（纯 JVM / JUnit4，不拉起 Compose 运行时）。
- 覆盖：动作键存在与三变体映射、默认文案一致、推荐透传 / 去重 / 截断、空兜底、兜底非伪造、册数真实注入、整句优先、缺统计兜底、负值夹零。
- JUnit4 重载自检：本单断言仅用 `assertEquals(String/Int/Boolean)`、`assertTrue/False`、`Regex.containsMatchIn`，未使用 `float[]` 重载，无 delta 缺失问题。

### 2.6 边界与不触碰项

- 未改规格文档；未删已有功能；未动其他页面。
- 未接图标资源：本单未引用任何 `R.drawable` / 图标常量；图标位留注释，待图标集合入后接 `ic_state_empty / ic_state_notfound / ic_state_offline`。
- 组件新增形参全部带默认值（`recommendations`、`localBookCount`、`actionLabel` 等），基线调用点源码兼容。

## 三、数据链与入口对照（生产者 → 持久化 → 消费者 → 校验）

1. 推荐词链：DAO 读取（BookDao / SearchKeywordDao）→ Room `books` / `search_keywords` 表持久化 → 宿主映射为 `List<String>` 注入 `recommendations` → `resolveEmptyRecommendations` 清洗校验 → 三行渲染；空表回落引导语。
2. 册数链：DAO count 查询 → Room `books` 表 → 宿主注入 `localBookCount` → `offlineBookCountText` 夹取装配；统计未取到（null）回落引导句，组件内不存在册数常量。
3. 动作链：宿主现有重试 / 导入 / 筛选入口 → `onAction` 形参 → 墨触闸（卡片 `rememberInkGesture`）或按钮点击 → 回调上抛宿主执行。

## 四、已知二阶影响与未闭合项（如实记录）

1. 基线 `BookshelfScreen.kt` 离线态在卡片宿主层另渲染一枚文字次按钮（基线注释：重试次按钮挂宿主层绕开 OFFLINE 闸）；本单卡内按 B17 分闸补了独立重试键，两处重试并存。宿主文件不在本单部分检出范围，收口其一留待宿主接线轮次处理。
2. `SearchNoResult / NotFound` 的导航落地（回搜索框换词、跳书架）在基线宿主未传 `onAction`，组件槽位与动作键已留，待接线轮次注入真实导航回调。
3. 单测与编译结果待云端 CI；本地未执行任何编译 / 测试命令。

## 五、可复现核查命令（只读）

```bash
# 规格锚点
grep -nE "empty|notFound|offline|三变体" docs/落文-规格切片/切片-25-卡片设计规格.md

# 动作键与解析器位置
grep -nE "enum class EmptyAction|fun resolveEmptyRecommendations|fun offlineBookCountText" \
  app/src/main/java/io/legado/app/ui/components/EmptyStateData.kt

# 改动文件内无 hex 色值、无写死册数
grep -nE "0x[0-9A-Fa-f]{6}|本地已有 [0-9]+ 本" \
  app/src/main/java/io/legado/app/ui/components/EmptyStateData.kt \
  app/src/main/java/io/legado/app/ui2/emptystate/EmptyStateVariants.kt \
  app/src/main/java/io/legado/app/ui/card/EmptyStateCard.kt

# 动作槽位闸：onAction != null 判定
grep -n "onAction != null" \
  app/src/main/java/io/legado/app/ui2/emptystate/EmptyStateVariants.kt \
  app/src/main/java/io/legado/app/ui/card/EmptyStateCard.kt
```

## 六、提交记录

- 代码实现提交 sha：`ce4103bc23a829121b50f80c18d9f851da5e9222`（四文件：EmptyStateData.kt / EmptyStateVariants.kt / EmptyStateCard.kt / EmptyStateDataTest.kt）。
- 交付报告提交 sha（HEAD，push 后远端同名）：本提交；以 `git rev-parse HEAD` 为准。
- 推送：`git push origin HEAD:wip/EMPTYACT`，单次推送。
- CI 状态：待云端流水线执行（含单测全绿判定）；本地未编译、未跑测试。

---

## 七、验收返修（2026-12-16，独立验收 FAIL 两处死键收口）

### 7.1 返修点 1：检索无果空态没有退出 / 返回入口

- 文件：`app/src/main/java/io/legado/app/ui/main/search/SearchPageScreen.kt`
- 改前（验收 D-1.1，`SearchPageScreen.kt:124`）：`SearchPageStage.Empty -> EmptyStateCard(kind = EmptyKind.NotFound, ...)` 未传 `onAction`，空态卡无任何退出 / 重搜入口，动作键成死键。
- 改后：
  1. `SearchPageBody` 新增形参 `onClose: () -> Unit`（`SearchPageScreen.kt:91`），注释标明与返回键 / 遮罩收起同一条「关浮层 + 清关键词」链路。
  2. Empty 档卡片接线 `onAction = onClose`（`SearchPageScreen.kt:133`），不空 lambda、不新造导航；键文案回落默认 `GoShelf`「去书架翻翻」= 退回书架。
- 动作 → 回调 → 入口三段链路：
  1. 动作键：NotFound 卡默认 `EmptyAction.GoShelf`（`EmptyStateCard.kt:198` 文案回落）。
  2. 宿主注入：`SearchPageBody.onClose`（`SearchPageScreen.kt:91`）← 浮层实参 `onClose = onClose`（`BookshelfScreen.kt:1876`）← `ShelfSearchOverlay.onClose` 形参（`BookshelfScreen.kt:1731`）。
  3. 真实入口：浮层 `onClose` 闭包（`BookshelfScreen.kt:587-590`）——`searchState = ShelfSearch.close(searchState)` 后 `onClearQuery()`；系统返回键 `BackHandler`（`BookshelfScreen.kt:434-436`）走同一等价链路（`ShelfSearch.close` + `onClearQuery`）。点动作键与按返回键收口到同一条退出路径。
- 调用面核验：`SearchPageBody` 全仓唯一调用点为 `BookshelfScreen.kt:1864`，签名新增形参已同步透传；无第二处宿主调用。

### 7.2 返修点 2：书架筛选零命中卡内 `onAction` 未传

- 文件：`app/src/main/java/io/legado/app/ui/main/bookshelf/BookshelfScreen.kt`
- 改前（验收 D-1.2，`BookshelfScreen.kt:1016`）：`ShelfFilterEmpty` 内 `EmptyStateCard(kind = EmptyKind.NotFound, ...)` 未传 `onAction`，卡内 `GoShelf` 键死键；退出动作只挂在卡外独立 `ShelfInkButton`。
- 改后：卡内补 `onAction = onClear`（`BookshelfScreen.kt:1021`），`actionLabel = "清除筛选"`（`BookshelfScreen.kt:1022`）；回调非空才落键，`onAction` 为空时卡片自隐藏不吞槽位。
- 动作 → 回调 → 入口三段链路：
  1. 动作键：NotFound 卡默认 `GoShelf`，文案覆盖为「清除筛选」（`BookshelfScreen.kt:1022`）。
  2. 宿主注入：`ShelfFilterEmpty.onClear` 形参（`BookshelfScreen.kt:1006`）← 调用点 `onClear = onClearShelfFilter`（`BookshelfScreen.kt:832`）。
  3. 真实入口：`InkShelfFragment.kt:194` `onClearShelfFilter = { filterState = filterState.reset() }`，复位筛选态回到全架；卡外 `ShelfInkButton(text = "清除筛选", onClick = onClear)`（`BookshelfScreen.kt:1023`）走同一 `onClear`。

### 7.3 纯函数映射与执行前校验（单测）

- `app/src/main/java/io/legado/app/ui/components/EmptyStateData.kt`：
  - `EmptyActionChannel` 枚举（`Discover / SearchRefocus / Shelf / Retry`），动作键 → 回调通道唯一映射 `EmptyAction.channel`；
  - 槽位闸纯函数 `emptyActionVisible(onAction: (() -> Unit)?): Boolean`，卡片三档与 variants 一档统一调用它判闸，不再各写一份 `!= null`。
- 单测（`app/src/test/java/io/legado/app/ui2/emptystate/EmptyStateDataTest.kt`，纯 JVM / JUnit4，不拉起 Compose）：
  - `动作键到宿主回调通道映射逐键钉死`：四键逐键断言通道（GoDiscover→Discover、GoSearch→SearchRefocus、GoShelf→Shelf、Retry→Retry）。
  - `动作键与回调通道一一对应不漏键`：动作键集合与通道集合等势，新增键未补映射即红。
  - `空回调不落出口按钮有回调才落键`：`emptyActionVisible(null)` 为 false，`emptyActionVisible {}` 为 true；空键不出按钮、非空才落键。
- 编译 / 测试执行状态：本地未跑 gradlew / gradle / javac / kotlinc，未执行单测；结果待云端 CI。

### 7.4 二阶 / 三阶影响（如实记录）

1. 返回栈行为：搜索空态出口键复用浮层 `onClose`，不新增导航栈帧；退出链路与返回键、遮罩点按、下滑收起一致，不改变返回栈层级，不引入第二套返回决策。
2. 重复按钮：书架筛选零命中现在卡内出口键与卡外「清除筛选」按钮并存，两者同挂 `onClear`；与既有离线空架「卡内重试键 + 宿主层次按钮」并存同类，本单未收口其一，留待宿主接线轮次统一。
3. 书架 host 生命周期：`onClearShelfFilter` 默认空 lambda；卡内键恒落（注入的 `onAction` 非空），不新增生命周期订阅、不订阅数据库；筛选复位仍在 Fragment 层 `filterState.reset()` 触发。
4. 槽位闸单源化：卡片 `EmptyShelf / NotFound / Offline` 三档与 `EmptyStateVariants` 一档统一走 `emptyActionVisible`；回调为 null 时整键不落、不留空格 / 多余分隔线，自隐藏子件不吞槽位。
5. 映射表收口：动作键语义（呈现层）与回调通道（实现层）映射集中在 `EmptyStateData.kt`，页面不再对字面 lambda；新增出口只补枚举与映射各一行。

### 7.5 未闭合项

1. 「回搜索框换词」聚焦输入框的回调未透传到 `SearchPageBody`：`GoSearch → SearchRefocus` 通道已映射，但搜索空态卡实际出口挂 `onClose`（Shelf 通道）；聚焦换词入口待后续轮次把 `FocusRequester` 向下透传后再接。
2. 搜索空态推荐候选行（`state.hot`）为纯展示行，点词重搜入口未做；候选行不可点。
3. `DataStoreScreen` / `InkExploreScreen` 既有 `onAction` 接线点本单未逐点复核，沿用基线。
4. 离线空架卡内重试键与宿主层次按钮并存的重复按钮，未在本单收口。

### 7.6 推送对账

- 修前远端基线：`git ls-remote origin wip/EMPTYACT` = `f655e7999e3869357b982b9012f622019b8fe0f2`（与本地 HEAD 一致）。
- 推送：单次 `git push origin HEAD:wip/EMPTYACT`；推送后以 `git ls-remote origin wip/EMPTYACT` 核验远端 HEAD 与本提交 sha 一致（核验结果见最终回复）。
- CI 状态：待云端流水线（含单测全绿判定）；本地未编译、未跑测试。
