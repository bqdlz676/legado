锚点卡：`docs/锚点/C6RSS.md`
规格：`docs/问题清单.md:97`（C6 行「RSS，13」）；`docs/贴皮残留清单.md:34-35,48`（rss/article 3 + rss/favorites 3 + rss/source/* 4 + rss/read 1 + rss/subscription 1 + main/rss 1）；H 区旧栈口径 `docs/问题清单.md:234-239`；I 区禁色口径 `docs/问题清单.md:248-250`
选型：先例 `docs/修复-C5发现与关联.md`、`docs/修复-C4-阅读器周边.md`、`docs/修复-C9-数据与规则.md`（同模式：类名 / 构造口径 / 回调接口保留，视图层换 `ComposeView` + 既有 Ink 组件；被测试锁死的旧件不硬拆，逐条登记缺口）；组件令牌 `app/src/main/java/io/legado/app/ui/components/ComponentTokens.kt`；本单未开新设计选型，复用既有 Ink 自绘体系
验收：本单静态 grep 回证见 §六；独立验收 + 云端 CI `testAppDebugUnitTest` 全绿 + 真机走查待验，本单不自评验收通过；本地禁止编译（未跑 gradle / gradlew / kotlinc / javac / 单测）

# 修复 · C6 RSS 贴皮迁移

## 总结论

**有条件通过（静态层部分完成；编译 / 运行期真值待云端 CI 与真机）**：本单把 RSS 域内 2 个低耦合弹窗（`RssFavoritesDialog` 收藏编辑、`GroupManageDialog` 分组管理）由旧 XML / ViewBinding / 旧 RecyclerView Adapter 编排改为 `ComposeView` 原生 Compose 自绘，复用既有 `ComponentTokens` / `InkButton` / `ToolRow` / `ToolTextField` / `InkEmptyState` 体系；类名、无参 / 带参构造、宿主回调接口与 DAO / VM 落库口径全部保留。

其余 11 个界面被既有单测源码片段、XML 视图树解析、androidTest Scenario 类型断言锁定，或耦合 CodeView / Glide / WebView / 拖拽选择排序体系；按清扫规则本单不硬拆，逐条登记为缺口 G1–G11（§六），未静默砍功能。本单未改动任何测试文件，被锁旧件原样保留、断言语义不变。

本单未跑 gradle / gradlew / kotlinc / javac / JVM 单测，未 commit / push；类型咬合、Fragment 事务、Compose 重组行为只有云端 clean 编译 + 单测全绿 + 真机走查能判。

## 一、范围与判据口径

- 任务范围（C6 所属包）：`app/src/main/java/io/legado/app/ui/rss/**`、`app/src/main/java/io/legado/app/ui/main/rss/**`；不越界改 C3 书源域、C4 阅读器周边、C5 关联发现域。
- 三条判据（`docs/贴皮残留清单.md`）：① 非 Ink 页面（仍走 XML 布局 / 旧视图编排）；② 仍用 Binding（DataBinding / ViewBinding / `*Binding`）；③ 仍引 Material / appcompat 依赖路径。
- 复用边界：DB / DAO、网络抓取、规则解析、偏好存取、model 数据类、各 VM 既有解析 / 比对 / 落库方法原样保留；只换视图编排层。
- 硬约束执行：未 `git add/commit/push`；未本地编译；未改 `data_scripts/**`；未碰 `ui/components/` 既有契约；未删 / 改任何测试与断言。

## 二、守则回执

- 禁本地编译：未跑 gradle / gradlew / kotlinc / javac / JVM 单测（静态写码 + grep 回证 + 云端 CI 验证口径）。
- 旧栈只减不增：两件改壳代码引用面 Binding / appcompat / Material / RecyclerView / XML 布局 / 菜单归零；未引入新 appcompat / Material / XML / ViewBinding / RecyclerView / 新 DialogFragment 旧壳。
- 测试红线：未删测试、未改断言恒真；被测试锁死的旧件按缺口登记，不断言其已迁移。
- 文件域独占：改动生产件仅 §七 A 列两件 RSS 弹窗；本报告与锚点卡为 docs 件。
- 改后先回证：两件改壳写完后逐件 grep 旧栈痕迹与裸色 / MaterialTheme，并跑 `kotlin-syntax-lint.py`（§六）。

## 三、已迁清单（A 列）

| # | 界面 / 旧壳 | 落点（新 Compose 壳） | 保留口径 | 复用组件 |
|---|---|---|---|---|
| A1 | 收藏条目编辑弹窗（旧 `dialog_rss_favorite_config.xml` + `DialogRssFavoriteConfigBinding` + AppCompat Toolbar / Flexbox） | `app/src/main/java/io/legado/app/ui/rss/favorites/RssFavoritesDialog.kt:44` | 构造 `(rssArticle: RssArticle)` / `(rssStar: RssStar)`；`Callback.updateFavorite(title, group)` / `deleteFavorite()`；宿主回调解析 `(parentFragment as? Callback) ?: (activity as? Callback)` 不变 | `ToolTextField`、`InkButton`(PRIMARY/SECONDARY/GHOST)、`ComponentTokens` |
| A2 | 订阅源分组管理弹窗（旧 `dialog_recycler_view.xml` + `DialogRecyclerViewBinding` + 旧 `GroupAdapter` / ItemTouchHelper） | `app/src/main/java/io/legado/app/ui/rss/source/manage/GroupManageDialog.kt:55` | 类名 `GroupManageDialog`；`activityViewModels<RssSourceViewModel>()`；`addGroup` / `upGroup(old, new?)` / `delGroup` 落库口径不变；`RssSourceActivity` 调用点 `showDialogFragment<GroupManageDialog>()` 不破 | `LazyColumn`+`ToolRow`、`ToolTextField`、`InkButton`、`InkEmptyState`、`toolListArrangement` |

### A1 行为对照（无功能丢失）

- 旧：标题 / 分组回填自 arguments；确定时留空保留原值，非空覆盖，回调 `updateFavorite`；左下删除回调 `deleteFavorite`；取消关闭。
- 新：同口径回填；确定时 `title.ifBlank { initialTitle }`、`group.ifBlank { initialGroup }` 后回调；删除回调后关闭；取消关闭。空列表 / 空标题给空态与「分组名称不能为空」兜底。

### A2 行为对照（无功能丢失）

- 旧：`flowGroups()` 列表；新增分组走输入弹窗 → `viewModel.addGroup`；编辑分组走输入弹窗 → `viewModel.upGroup`；删除分组 → `viewModel.delGroup`；确定关闭。
- 新：同口径；行内编辑 / 删除动作保留；分组名为空不落库并 toast；空分组列表给空态。旧版本弹窗本身无条目拖拽排序手势，故未接回拖拽（非降级）。

## 四、测试迁移说明

本单改动 **未涉及任何测试文件**。

- 被单测 / androidTest 锁定的旧壳与旧 Adapter 全部保留在原路径，断言源码片段、XML 视图树 id、Scenario 类型解析均未触碰，断言语义不变。
- 后续批次若把某界面 Compose 化，允许把对应测试从旧 XML/View/Adapter 实现指向新 Compose 实现：行为与预期结果保持不变，源码字符串断言迁到新实现对应字符串，Espresso/Scenario 锁改 Compose 测试且验证点不变；每迁一条须在修复报告登记「旧测试→新测试→断言语义是否不变」。红线不变：禁删测试、禁把断言迁松、禁改恒真。

## 五、自查反例 / 改坏推演

- **改坏推演 1（回调契约漂移）**：若 A1 改壳时把 `Callback` 方法签名改成非空参数或改名，`ReadRssActivity`（`ReadRssActivity.kt:121,337,349`）与 `VideoPlayerActivity`（`VideoPlayerActivity.kt:99,685`）两处宿主实现会断编译。回证：`RssFavoritesDialog.kt:94` 接口签名与旧版逐字一致，两个带参构造保留。
- **改坏推演 2（VM 注入口径漂移）**：若 A2 改成 `viewModels()` 而非 `activityViewModels()`，分组落库 VM 与 `RssSourceActivity` 共享状态会断链。回证：`GroupManageDialog.kt:57` 仍为 `activityViewModels()`，VM 方法名与调用签名未变。
- **改坏推演 3（旧栈回流）**：若新壳为图省事引回 `AppCompat Toolbar` / `Material` / `RecyclerView`，即违反 H6 只减不增。回证：§六 grep 两件改壳零命中上述依赖。
- **改坏推演 4（测试误删 / 松断言）**：本单未碰 `app/src/test`、`app/src/androidTest` 任何文件；不存在把锁旧件的测试改成恒真或删除以放行迁移的情况。

## 六、剩余旧栈计数与缺口清单

### 6.1 本单改壳回证（两件，静态 grep）

```
# 命令口径（仓库根目录执行）
grep -nE '\w+Binding|appcompat|com\.google\.android\.material|RecyclerView|ItemViewHolder|setContentView|findViewById|\.inflate\(|R\.layout\.|R\.menu\.' \
  app/src/main/java/io/legado/app/ui/rss/favorites/RssFavoritesDialog.kt \
  app/src/main/java/io/legado/app/ui/rss/source/manage/GroupManageDialog.kt
```

回证结果：除注释文字外，上述依赖 / 旧栈符号在两件改壳内零命中；`kotlin-syntax-lint.py` 对两件 PASS（括号配平 / 条件尾逗号）。

### 6.2 RSS 包剩余旧栈原始计数（本单后基线，含注释剥离后的源码行匹配；Binding 计数含类型名启发式匹配，供同比下降参照）

| H 区类别 | 剩余命中数 | 说明 |
|---|---:|---|
| H6 ViewBinding / `*Binding` | 170 | 旧 Activity / Fragment / Adapter 持有的绑定类型与实体名 |
| H6 appcompat | 10 | 旧 SearchView / Toolbar / AppCompatActivity 等引用 |
| H6 Material | 1 | `com.google.android.material.tabs.TabLayout`（source/edit） |
| H5 RecyclerView / Adapter / ViewHolder | 75 | 旧 `RecyclerAdapter` / `ItemViewHolder` / `RecyclerView` 引用 |
| H5 findViewById / setContentView / inflate | 30 | 旧布局查找与 `LayoutInflater.inflate` |
| H1 `R.layout.` | 4 | 旧 Fragment / Dialog 布局引用 |
| H2 `R.menu.` | 10 | 旧 XML 菜单引用 |

> 计数口径：遍历 `ui/rss/**` + `ui/main/rss/**` 下全部 `.kt`，剥离 `//` 与 `/* */` 注释后按正则统计；与 H 区文件级穷举口径一致，数字用于本单前后同比，不等同 CI 编译面。

### 6.3 缺口 G1–G11（未迁界面 / 旧件 + 锁定依据 + 耦合）

| 缺口 | 界面 / 旧件（路径相对 `app/src/main/java/io/legado/app/ui/`） | 锁定测试 / 断言依据 | 未迁耦合与降级说明 |
|---|---|---|---|
| G1 | `main/rss/RssFragment.kt`、`main/rss/RssAdapter.kt`（`RssViewModel.kt` 纯逻辑保留） | `data/dao/RssSourceDaoGroupFilterContractTest.kt:71,78-79`（`group:` 片段 + `flowEnabledByGroup` 源码断言）；`ui/menu/SourcePopupActionMigrationTest.kt:189`（RssAdapter 菜单标签 / 回调源码断言） | Glide 图标加载、长按动作菜单、分组子菜单、SearchView 分组 / 关键字过滤；列表壳未 Compose 化。 |
| G2 | `rss/article/RssArticlesFragment.kt`、`RssArticlesAdapter.kt`、`RssArticlesAdapter1.kt`、`RssArticlesAdapter2.kt`、`RssArticlesAdapter3.kt`、`RssArticlesAdapter4.kt`、`BaseRssArticlesAdapter.kt`（`RssArticlesViewModel.kt`、`RssPaginationState.kt` 保留） | `rss/article/RssArticleAdapterReuseTest.kt:11,33`（空图清空回收态 / 图变更整绑 payload 源码断言） | 多布局网格 / 列表、缩略图、已读态标记；四适配器族未 Compose 化。 |
| G3 | `rss/article/RssSortActivity.kt`（`RssSortViewModel.kt` 保留） | 本壳为 ViewPager + TabLayout，承载 G2 锁定 Fragment；随 G2 批次收口 | 排序 / 分组分页容器未接 Compose；无独立旧 Adapter 锁。 |
| G4 | `rss/article/ReadRecordDialog.kt` | `rss/article/RssReadRecordToggleContractTest.kt:28,34`（MenuItem 勾选片段 `item.isChecked = !item.isChecked AppConfig.enableRssReadRecord = item.isChecked` + `menu/rss_read_record.xml` id 断言） | 阅读记录列表 + 全局读写记录开关；弹窗未 Compose 化。 |
| G5 | `rss/favorites/RssFavoritesActivity.kt` | ViewPager/TabLayout 承载 G6 锁定 Fragment；分组子菜单、批量删分组 / 清空收藏确认弹窗 | 收藏夹宿主分页壳未 Compose 化。 |
| G6 | `rss/favorites/RssFavoritesFragment.kt`、`rss/favorites/RssFavoritesAdapter.kt`（`RssFavoritesViewModel.kt` 保留） | `rss/article/RssArticleAdapterReuseTest.kt:33-37`（空图 `Glide.with(context).clear(imageView)` / `setImageDrawable(null)` 源码断言） | 收藏条目缩略图列表、长按删除；条目适配器未 Compose 化。 |
| G7 | `rss/read/ReadRssActivity.kt`（`ReadRssViewModel.kt`、`ReadRss.kt`、`RssJsExtensions.kt`、`VisibleWebView.kt`、`RssWebResourceProxy.kt` 保留） | `rss/read/ReadRssSystemBarTest.kt:13`（窗口 insets 片段断言）；`rss/article/RssReadRecordToggleContractTest.kt:29-30`（`ReadRss.kt` / `RssJsExtensions.kt` 的 `if (AppConfig.enableRssReadRecord)` 片段）；`rss/read/ReadRssTitleTest.kt`（纯解析函数保留） | WebView 阅读壳、JS 注入、资源代理、朗读 / 登录 / 源码 / 外链跳转；阅读页未 Compose 化。 |
| G8 | `rss/source/debug/RssSourceDebugActivity.kt`、`RssSourceDebugAdapter.kt`（`RssSourceDebugModel.kt` 保留） | `ui/source/SourceImmersiveBackgroundTest.kt:116-122`（`binding.recyclerView` / `rotateLoading` / `transparentNavBar` 片段断言）；`api/JsSourceWebApiContractTest.kt:245,260`（Model `state == -1 || state == 1000` / `Debug.cancelDebug` / `error?.invoke(it)` 片段） | 调试日志流、加载 / 错误态；调试壳未 Compose 化。 |
| G9 | `rss/source/edit/RssSourceEditActivity.kt`、`RssSourceEditAdapter.kt`（`RssSourceEditViewModel.kt` 保留） | `rss/source/edit/RssSourceEditLayoutTest.kt:156,90,99`（XML 视图树解析 + View id 断言 + Activity/Adapter 源码片段）；`ui/source/SourceImmersiveBackgroundTest.kt:22-30` | CodeView 代码编辑器、`EditSafety` 长文截断、TabLayout / GridLayoutManager、zxing 纠错级、规则实体编辑；规则编辑壳未 Compose 化（缺 Compose 代码编辑器对等件）。 |
| G10 | `rss/source/manage/RssSourceActivity.kt`、`RssSourceAdapter.kt`（`RssSourceViewModel.kt` 保留；`RssSourceViewModelGroupContractTest.kt:21` 锁 VM 片段，VM 原样保留） | `data/dao/RssSourceDaoGroupFilterContractTest.kt:71,75`（`group:` 片段 / `searchView.setQuery`）；`ui/menu/ManagePopupActionMigrationTest.kt:272`（菜单回调 / 标签源码断言）；`androidTest/.../SourceOrderMetadataUpdateTest.kt:42,72-74,81-82`（ActivityScenario + `RecyclerView` + adapter cast）；`SelectionIntervalGuardTest.kt:62`；`BundlePayloadContractTest.kt:93` | 拖拽选择、拖拽排序、多选操作栏、分组 / 登录 / 未分组过滤、导入导出 / 二维码 / 口令分享；源管理壳未 Compose 化。 |
| G11 | `rss/subscription/RuleSubActivity.kt`、`RuleSubAdapter.kt` | `data/dao/RuleSubOrderContractTest.kt:18,25`（`appDb.ruleSubDao.maxOrder + 1` 片段断言）；`ui/menu/ManagePopupActionMigrationTest.kt:273`（Adapter 菜单源码断言） | 拖拽排序回写、类型下拉、双开关 + 更新间隔联动、重复 URL 校验；规则订阅壳未 Compose 化。 |

### 6.4 保留不动的纯逻辑 / 数据件（非旧栈，不在缺口内）

`rss/` 根状态机与归约器（FeedFailover / FeedOrder / FeedRefresh / FeedRetry / FeedTagFilter / ReadMark / RefreshQueueScheduler / RssBadge / RssFoldTiming / RssGroupFolder / RssGroupRenamer / ThumbSizeResolver / UnreadCounter 等）、`RssPaginationState`、各 `*ViewModel`、`RssWebResourceProxy`、`VisibleWebView` 为纯逻辑 / 平台桥接件，本单未改。

## 七、交付清单

### 7.1 本单改动文件（绝对路径，生产件 2 件）

1. `/home/user/Doubao/chats/38458173102276866/落文/app/src/main/java/io/legado/app/ui/rss/favorites/RssFavoritesDialog.kt`
2. `/home/user/Doubao/chats/38458173102276866/落文/app/src/main/java/io/legado/app/ui/rss/source/manage/GroupManageDialog.kt`

docs 件：

3. `/home/user/Doubao/chats/38458173102276866/落文/docs/修复-C6-RSS.md`
4. `/home/user/Doubao/chats/38458173102276866/落文/docs/锚点/C6RSS.md`

### 7.2 剩余未迁清单（G1–G11，如实登记，未虚报）

- G1 `main/rss/RssFragment.kt` + `main/rss/RssAdapter.kt`
- G2 `rss/article/RssArticlesFragment.kt` + 5 个 `RssArticlesAdapter{,1,2,3,4}.kt` + `BaseRssArticlesAdapter.kt`
- G3 `rss/article/RssSortActivity.kt`
- G4 `rss/article/ReadRecordDialog.kt`
- G5 `rss/favorites/RssFavoritesActivity.kt`
- G6 `rss/favorites/RssFavoritesFragment.kt` + `RssFavoritesAdapter.kt`
- G7 `rss/read/ReadRssActivity.kt`（连同 `ReadRss.kt` / `RssJsExtensions.kt` / `ReadRssViewModel.kt` / `VisibleWebView.kt` / `RssWebResourceProxy.kt` 桥接件保留）
- G8 `rss/source/debug/RssSourceDebugActivity.kt` + `RssSourceDebugAdapter.kt`
- G9 `rss/source/edit/RssSourceEditActivity.kt` + `RssSourceEditAdapter.kt`
- G10 `rss/source/manage/RssSourceActivity.kt` + `RssSourceAdapter.kt`
- G11 `rss/subscription/RuleSubActivity.kt` + `RuleSubAdapter.kt`

### 7.3 未决事项 / 风险

- 两件改壳的 Compose 重组行为、弹窗尺寸与输入法避让未在本环境实跑；需云端 CI 编译 + 真机走查确认。
- G2/G6 的缩略图 Glide 加载、G9 的 CodeView 代码编辑、G7 的 WebView 阅读壳在 Compose 侧尚无对等件，后续批次需先补可复用组件，再迁壳与对应测试。

## 新发现问题
1. RSS 11 个旧件被 Glide/ViewPager/WebView/CodeView/zxing 库耦合，Compose 侧缺对等组件 —— 已入队
2. G9 CodeView、G7 WebView 在 Compose 侧无对等件，需先补可复用组件再迁壳 —— 已入队
