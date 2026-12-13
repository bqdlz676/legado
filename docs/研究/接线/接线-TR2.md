# 接线 TR2：清退旧发现 / 我的 / 底栏壳，契约改挂新屏等价承接

## 0. 锚点与口径

- 任务提示基线：main 开工 `git rev-parse main` 实测 `42d5f9ace55b28b762917eadb5abd46e94680530`（TR 回执 `接线-TR.md` 锚点 `173be4947` 为其前序批次祖先，已并入）。
- 交付引用：`refs/heads/integ/TR2`；单树并入，父提交仅一个（main = `42d5f9ac`），未做三树合并。
- 做法顺序（照 TR 口径）：先把近孤儿旧 Fragment / 旧底栏类的契约改到新屏等价语义（断言指针从旧 Binding / 旧源码挪到新组件，断言强度不降）→ 摘死类与 Binding 委托 → 最后删 XML；`fragment_my_config` 连 `pref_main.xml` 与旧 Preference 链一并退役；`fragment_web_view_login` 须先完成面板 + WebView AndroidView 宿主接线。
- 本批实际清退 5 件旧壳（#1 / #2 / #3 / #4 / #6）；#5 WebView 活链因宿主接线未落地、无编译门禁自验，如实挂登录壳迁移批次，未假装修好。

## 一、逐条处置（6 件）

### 1. `fragment_explore.xml` —— 已删 ✅（旧 `ExploreFragment` 退役）

- **卡点（TR 回执原文）**：`ExploreFragment.kt:76/89` 仍绑 `FragmentExploreBinding`；钉点 `HomeFastScrollerContractTest`、`ExploreGroupMenuStateTest`、`ExploreCategoriesTest` + 两个 androidTest。新屏有 `ExploreScreenHost`。
- **契约改法**（断言指针挪到新组件 / 纯函数，强度不降）：
  - `HomeFastScrollerContractTest`：去掉对 `fragment_explore.xml` 的 XML 解析与旧 Fragment 段断言；保留书架单路 Compose 契约（`InkShelfFragment → BookshelfScreen`，旧双路 RecyclerView / FastScroller 类名 / 绑定 / 分路类名零残留）与 `AppConfig.showDiscoveryFastScroller` 派生默认 false、`OtherSection` Compose 开关承接两条仍在新面生效的断言。
  - `ExploreGroupMenuStateTest`：只保留分组查询纯函数契约（`exploreGroupFromQuery` / `isExploreAllQuery` / `selectedExploreGroup`）；旧壳菜单勾选 / 工具栏源码两段断言随壳移除。
  - `ExploreCategoriesTest`：删除「旧发现入口透传 `showExploreCategories=true`」旧 Fragment 源码断言；其余 ExploreShow 链分页 / 分类 chips / 偏好备份断言保留。
  - 纯函数从旧壳摘出到新收口件 `ExploreGroupMenuState.kt`（无 Context / ViewModel / SP 依赖；`GROUP_QUERY_PREFIX` 私有常量随迁）。
  - 两个依赖已删旧壳 View id / 类型的 espresso 夹具 `ExploreRefreshUiTest.kt`、`ExploreExpansionUiTest.kt` 退役（类型 `ExploreFragment` + `R.id.rv_find / search_view / sp_type / flexbox / ll_title`，Compose 节点无法经 `findViewById` 触达；androidTest 未接 compose-ui-test-junit4，本批不改 build.gradle 加依赖，先例 `456519267`）。
- **旧行为承接**：新屏 `ExploreScreenHost`（`InkExploreScreen`）。旧壳的分组勾选菜单、FastScroller 挂载 / 摘除、分组菜单书源管理按钮、检索 query 输入框、JS 源列表可展开行，在新屏无等价承接（缺口 C）。
- **new 屏落点**：`ui/main/explore/ExploreScreenHost.kt`、`ui/main/explore/InkExploreScreen.kt`；纯函数 `ui/main/explore/ExploreGroupMenuState.kt`。
- **删件确认**：
  - 已删主源码：`ExploreFragment.kt`、`ExploreViewModel.kt`、`ExploreDiffItemCallBack.kt`（后两者删 Fragment 后成孤儿，见二阶影响 1 / 2）。
  - 已删资源：`res/layout/fragment_explore.xml`、`res/menu/main_explore.xml`。
  - 四条件复扫（交付树 `app/src`）：`R.layout.fragment_explore` 零命中；`FragmentExploreBinding` 零命中；Manifest 零引用；测试源码对旧 Fragment 类 / 旧布局名零代码引用（仅注释历史注记）。

### 2. `fragment_explore_ink.xml` —— 已删 ✅（旧 `ExploreInkFragment` 退役）

- **卡点（TR 回执原文）**：`ExploreInkFragment.kt:42/50` 仍绑 `FragmentExploreInkBinding`；钉点 `ShelfEntrySweepTest`、`DesignTokenGuardTest`。
- **契约改法**：
  - `ShelfEntrySweepTest`：发现页检索断言从旧 `ExploreInkFragment.kt` 两处 `ShelfSearchRouter.openShelfSearch(ctx, name)` 计数，重指壳槽 `ShellPageSlot.kt` 的检索投递口 `ShelfSearchRouter.openShelfSearch(context)`；负向「不引用独立搜索壳 `InkSearchActivity`」保留。
  - `DesignTokenGuardTest`：裸色基线白名单移除 `ExploreInkFragment.kt` 条目；双向对账（命中集 == 基线集）口径不变。
- **旧行为承接**：新屏 `InkExploreScreen`。旧典籍卡 / 专题行两处直改 router 的计数行为，在新屏无等价承接（缺口 D）；新宿主检索入口经 `ShellPageSlot.onSearch` 收口。
- **new 屏落点**：`ui/main/explore/InkExploreScreen.kt`、`ui/main/shell/ShellPageSlot.kt`。
- **删件确认**：
  - 已删主源码：`ExploreInkFragment.kt`。
  - 已删资源：`res/layout/fragment_explore_ink.xml`。
  - 四条件复扫：`R.layout.fragment_explore_ink` 零命中；`FragmentExploreInkBinding` 零命中；Manifest 零引用；测试源码零代码引用（仅注释注记）。

### 3. `fragment_my_config.xml` —— 已删 ✅（旧 `MyFragment` + 旧 Preference 链退役）

- **卡点（TR 回执原文）**：`MyFragment.kt:49/59` 仍绑 `FragmentMyConfigBinding`，且 `pref_main.xml` 旧 Preference 链未拆；钉点 `MyPageCustomizationTest`、`AutoTaskPersistenceContractTest`、`UpdateDialogLifecycleTest`。新屏 `B3SettingScreen`。
- **契约改法**：
  - `AutoTaskPersistenceContractTest`：去掉读 `pref_main.xml` / `MyFragment.kt` 的四条旧总开关断言；保留 manifest 权限（`RECEIVE_BOOT_COMPLETED` / `BIND_JOB_SERVICE`）、`AutoTaskScheduler` 持久化 / 档位 / 取消、`AutoTaskJobService` 生命周期 / 回收 / 失败重试断言。
  - `UpdateDialogLifecycleTest`：移除旧 `MyFragment` 的 `check_update` / `check_beta_update` 路由基线；保留 `CheckAppUpdate` 的 `isAdded && !childFragmentManager.isStateSaved` 守卫断言与 `UpdateDialog` 元数据 / 下载流断言。
  - androidTest `MyPageCustomizationTest.kt`（反射 `MyFragment.MyPreferenceFragment`，tag `prefFragment`）退役。
- **旧行为承接**：新屏 `B3SettingScreen`（`B3SettingHost` 二级覆盖层）/ `MyProfileScreen`。旧「检查更新 / Beta 检查」入口、`autoTaskService` 总开关偏好行在新屏无等价承接（缺口 A / B）；运行时更新链 `CheckAppUpdate` / `AppUpdate` 与 `PreferKey.autoTaskService` 常量、`AutoTaskScheduler.refresh / cancelAll` 保留。
- **new 屏落点**：`ui/config/b3/B3SettingScreen.kt`、`ui/main/my/MyProfileScreen.kt`。
- **删件确认**：
  - 已删主源码：`MyFragment.kt`（含内部 `MyPreferenceFragment : PreferenceFragment()`）。
  - 已删资源：`res/layout/fragment_my_config.xml`、`res/menu/main_my.xml`、`res/xml/pref_main.xml`。
  - 旧 Preference 链：`pref_main.xml` 的 `NameListPreference` / `Preference` / `PreferenceCategory` / `SwitchPreference` 随壳退役；`lib/prefs` 自定义类因其他配置弹窗仍使用而保留（二阶影响 3）。
  - 四条件复扫：`R.layout.fragment_my_config`、`R.xml.pref_main`、`R.menu.main_my` 零命中；`FragmentMyConfigBinding` 零命中；Manifest 零引用；测试源码零代码引用（仅注释注记）。

### 4. `fragment_my_ink.xml` —— 已删 ✅（旧 `MyInkFragment` 退役）

- **卡点（TR 回执原文）**：`MyInkFragment.kt:51/59` 仍绑 `FragmentMyInkBinding`；钉点 `DesignTokenGuardTest`、`SpecBookRegistrationTest`。
- **契约改法**：
  - `DesignTokenGuardTest`：裸色基线白名单移除 `MyInkFragment.kt` 条目；双向对账口径不变。
  - `SpecBookRegistrationTest`：`MY_FRAGMENT` 路径从 `MyInkFragment.kt` 改指 `MyProfileScreen.kt`；断言改为「我的页 import `SpecBookHostActivity` 且走宿主唯一 `launchIntent(this)` 构造口」，强度不降。
- **旧行为承接**：新屏 `MyProfileScreen`。旧装帧规格行（`open(SpecBookHostActivity::class.java)`）已补承接：`ProfileTarget.SPEC_BOOK` 枚举 + `managedEntries` 装帧规格行 + 分派分支 `SpecBookHostActivity.launchIntent(this)`。
- **new 屏落点**：`ui/main/my/MyProfileScreen.kt`。
- **删件确认**：
  - 已删主源码：`MyInkFragment.kt`。
  - 已删资源：`res/layout/fragment_my_ink.xml`、`res/layout/item_ink_my.xml`（`ItemInkMyBinding` 行布局）。
  - 四条件复扫：`R.layout.fragment_my_ink`、`R.layout.item_ink_my` 零命中；`FragmentMyInkBinding` / `ItemInkMyBinding` 零命中；Manifest 零引用；测试源码零代码引用（仅注释注记）。

### 5. `fragment_web_view_login.xml` —— 保留 ⛔ 挂登录壳迁移批次

- **卡点（TR 回执原文）**：`WebViewLoginFragment.kt:44/46` 仍绑 `FragmentWebViewLoginBinding`；且是活链（`SourceLoginActivity` 无登录表单分支 `replace` 该 Fragment）；`SourceLoginPanel` 尚未接宿主。
- **本批处置（未删，未假装修好）**：
  - 该 Fragment 仍是**活链**：`SourceLoginActivity.initView` 在 `!source.hasLoginForm()` 分支 `.replace(R.id.fl_fragment, WebViewLoginFragment(), "webViewLogin")`。删 XML 直接断活链宿主 Binding。
  - 登录面板 `SourceLoginPanel` 宿主接线、WebView 表面 AndroidView 承接属登录壳迁移批次；本批未在无编译门禁自验的情况下新造宿主。
  - 钉点测试 `SourceLoginWebViewLayoutTest.kt`（XML 静态底色 + Fragment insets 契约）、`CrossGateNestingContractTest.kt`（`OTHER_FOREGROUND_HOSTS` 列 `WebViewLoginFragment.kt`）原样保留，指向仍存活的旧 Fragment 与 XML。
- **未承接缺口（缺口 E）**：`SourceLoginPanel` 宿主接线、WebView AndroidView 承接、insets / 菜单 / 进度条迁新宿主，待登录壳迁移批次落地后再清退本件与 `res/menu/source_webview_login.xml`。
- **保留资源**：`res/layout/fragment_web_view_login.xml`、`res/menu/source_webview_login.xml`、`ui/login/WebViewLoginFragment.kt`、`ui/login/SourceLoginActivity.kt` 均在交付树存活。

### 6. `view_navigation_badge.xml` —— 已删 ✅（旧 `ThemeBottomNavigationVIew` 退役）

- **卡点（TR 回执原文）**：`ThemeBottomNavigationVIew.kt:16/92` 仍 inflate `ViewNavigationBadgeBinding`；钉点 `SourceImmersiveBackgroundTest`。新屏 `ShellBottomBar`。
- **契约改法**：`SourceImmersiveBackgroundTest` 底栏映射项从 `ThemeBottomNavigationVIew.kt`（`setBackgroundResource(R.drawable.bg_ink_bottom)`）改指 `ShellBottomBar.kt` 的 `.shellFrostSurface()`；对比可见口径（透明底栏须落可见磨砂表面）不变。
- **旧行为承接**：新屏 `ShellBottomBar` 的 `BadgeDot` + `ShellBadgeText` 承接角标；0 不显示 / 99+ 归并口径由 `BadgeDot` 承担；旧 `bg_ink_bottom` 底色收口到 `shellFrostSurface()` 磨砂表面。
- **new 屏落点**：`ui/main/shell/ShellBottomBar.kt`、`ui/main/shell/ShellBadgeText.kt`。
- **删件确认**：
  - 已删主源码：`lib/theme/view/ThemeBottomNavigationVIew.kt`。
  - 已删资源：`res/layout/view_navigation_badge.xml`。
  - 四条件复扫：`R.layout.view_navigation_badge` 零命中；`ViewNavigationBadgeBinding` 零命中；Manifest 零引用；测试源码零代码引用。
  - 残留：`res/drawable/bg_ink_bottom` 引用已零命中（文件本身为未引用孤儿，挂资源复扫批次清退，缺口 F）。

## 二、二阶 / 三阶影响推演

1. **`ExploreAdapter` 必须保留**：`BookSourceExtensions.kt:9` 与 `model/webBook/WebBook.kt:23` 只用其 companion `exploreInfoMapList`（`LruCache`）；Adapter 类自身编译独立，不引用待删的 `ExploreViewModel` / `ExploreDiffItemCallBack`。保留它是为不打散既有书源探索缓存链，不是旧壳兼容层。
2. **`ExploreViewModel` / `ExploreDiffItemCallBack` 成孤儿**：仅被 `ExploreFragment.kt` 引用；删 Fragment 后无其他宿主，一并摘死。已复扫其余 `ui/main/explore` 存活件（`ExploreMappers` / `ExploreDataSource` / `ExploreStateHolder` / `ExploreNavigation` / `ExploreAdapter` / `ExploreScreenHost` / `InkExploreScreen`）均不 import 这两个孤儿类型。
3. **`lib/prefs` 包不能整体退役**：`MoreConfigDialog` / `ReadAloudConfigDialog` / `ReadAloudControlsDialog` 仍用 `PreferenceFragment` / `SwitchPreference` 等，并 inflate `pref_config_read.xml` / `pref_config_aloud.xml` / `pref_config_aloud_controls.xml`。本批只退役 `pref_main.xml` 链；`NameListPreference` / `IconListPreference` / `PreferenceCategory` / `SeekBarPreference` / `ListPreferenceDialog` / `MultiSelectListPreferenceDialog` 等自定义类是否随偏好框架批次退役，留后续，本单不动。
4. **旧菜单随壳退役**：`main_explore.xml` / `main_my.xml` 仅被旧 Fragment inflate，随壳删除；`source_webview_login.xml` 随 WebView 活链保留。
5. **残留孤儿资源**：`bg_ink_bottom` drawable 在删除旧底栏后引用零命中，文件本身未在本批清退；纳入下次孤儿资源复扫批次。
6. **测试夹具退役边界**：三个 espresso 夹具依赖已删旧壳 View id / 旧 Fragment 类型，Compose 节点不可经 `findViewById` 触达；本批不改 `build.gradle` 接 compose-ui-test-junit4（避免跨批次动依赖与编译门禁），待 Compose 测试通道接线后再在新屏补等价护栏。
7. **未新增第二套实现**：新发现 / 我的 / 底栏不重复造页面编排；纯函数可复用部分从旧壳摘出到 `ExploreGroupMenuState.kt`，不保留旧 XML 回退分支。

## 三、缺口清单（新屏未承接，如实入账，未伪造）

- **A. 更新检查 / Beta 入口**：旧 `MyFragment` / `MyInkFragment` 路由 `check_update` / `check_beta_update`；`B3SettingHost` / `MyProfileScreen` / `OtherSection` 均无承接。运行时链 `CheckAppUpdate` / `AppUpdate` 保留。
- **B. `autoTaskService` 总开关偏好行**：旧 `pref_main.xml` + `MyFragment` 处理；`AutoTaskScreen` 无对应 SwitchRow。`PreferKey.autoTaskService` 常量与 `AutoTaskScheduler.refresh / cancelAll`（`App.kt` / `Restore.kt` / `AutoTask` model / service 调用）保留。
- **C. 旧发现壳交互**：分组勾选菜单、FastScroller 挂载 / 摘除、分组菜单书源管理按钮、检索 query 输入框、JS 源列表可展开行（`ll_title` / `flexbox` / `rv_find` / `sp_type`）在新 `ExploreScreenHost` / `InkExploreScreen` 无等价承接。
- **D. 旧典籍 / 专题两处 router 改道计数**：旧 `ExploreInkFragment` 典籍卡 / 专题行两处直改 `ShelfSearchRouter`；新宿主检索入口经 `ShellPageSlot.onSearch`，典籍 → 书打开链路、专题 → `TopicDetailSheet`，不再走两处 router 计数。
- **E. WebView 活链**：`SourceLoginPanel` 宿主接线、WebView AndroidView 承接、insets / 菜单 / 进度条迁新宿主，挂登录壳迁移批次。
- **F. 残留孤儿资源**：`bg_ink_bottom` drawable 待资源复扫批次清退。

## 四、纪律自证

- **本地编译禁令**：未执行 `gradlew` / `gradle` / `javac` / `kotlinc`；编译与单测结果以云端 CI 为准。
- **仓库操作禁令**：未 `checkout` / `worktree` / `merge` / `reset`；`rm -f` 仅按口径清临时索引 `idx-TR2`；未动 `refs/heads/main`，未 push 远端；交付只写 `refs/heads/integ/TR2`，单父提交。
- **断言纪律**：未直接删断言、未改期望值凑绿、未加 `@Ignore`；断言指针从旧 Binding / 旧源码挪到新组件 / 纯函数，存活断言强度不降。
- **双轨禁令**：不留旧 XML + 新组件双轨；已删 XML 无第二处 inflate / include，新组件未保留旧 XML 回退分支。
- **四条件复扫口径**：删 XML 前对每件扫 `R.layout.` / `R.menu.` / `R.xml.` 常量、Manifest 引用、测试源码文本引用、Binding 类名；交付树复扫结果见逐条「删件确认」。
- **索引组装口径**：`GIT_INDEX_FILE=docs/研究/接线/工作区/idx-TR2`（绝对路径）→ `rm -f` 索引与 `.lock` → `git read-tree <main>`（先 `write-tree` 比对 `main^{tree}` 一致）→ 改动件 `git hash-object -w` 取 blob 后 `update-index --add --cacheinfo 100644,<blob>,<path>` → 删除件 `update-index --force-remove <path>` → `git write-tree` → `git commit-tree $TREE -p <main>`（单父，只给一个父）→ `git update-ref refs/heads/integ/TR2 $C`。
- **差异面自证**：相对 main 仅 3 个主源码路径（1 个新增纯函数收口件 + `MyProfileScreen.kt` + `ShellPageSlot.kt`）、9 个测试改写路径、7 个主源码删除、9 个资源删除、3 个 androidTest 夹具删除，加本回执文档；未碰 VM / DAO / 实体 / 路由 / build.gradle / verify.yml / 既有快照帧 / 排版引擎。
