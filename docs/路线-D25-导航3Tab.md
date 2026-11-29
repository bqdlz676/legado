# 路线 · D25 导航 3 Tab（书架 · 发现 · 设置 + 书架页下拉搜索浮层）

> 本页是 D25 派单的输入附件：只出**导航壳 3 Tab 的结构 / 路由 / 适配与跨模块接口边界**，**不写业务页面**；不写代码、不改 `app/src/**` 既有代码 / 脚本 / 既有文档、不执行 git 写操作、不编译。路线分歧回传总控裁定，不得自行改规格。
> 仓库：`/home/user/Doubao/chats/38454122521460994/legado`；分支 `wip/q549-q553-20261129`，HEAD `d713893`。
> 本路线只覆盖 D25 行（N-014 / F-13·F-23）：底部三槽结构、槽位路由与返回决策、书架页下拉搜索浮层入口形态、跨页检索改道接口、导航图标 4→3 适配边界；搜索结果 / 去重 / 历史 / 热门 / 分页 / 联网等检索逻辑仍归 D1~D7（U8），本单不重写。

守则回执：
- 指纹：docs/机制-文档子代理必读.md=6dd8114a6a74；docs/机制-总控必读.md=4321d8bda542；docs/机制-子代理必读.md=ab354b280391；docs/机制-验收代理必读.md=51472ea750a4
- 逐字引用 1：「`grep -rn` 扫 `data_scripts/` 与 `docs/`，找出同类脚本、同类台账、同类文档。」（docs/机制-文档子代理必读.md:8）
- 逐字引用 2：「已有结论只标注「同因已见 `文件:行`」，**不重复论证**」（docs/机制-文档子代理必读.md:10）
- 逐字引用 3：「报告头必须带当前必读文件的 sha256 指纹与三条逐字引用，`check-onboarding.py` 会机检，缺则整单不通过。」（docs/机制-文档子代理必读.md:38）
- 逐字引用 4：「禁 git 写操作；禁编译；机制/文档类代理允许复用（≤3 次，且须上次已收口）。」（docs/机制-文档子代理必读.md:39）
- 逐字引用 5：「修红的最小改动单、独立验收单；新功能单停发（本夜违反过一次，已登记）。」（docs/机制-总控必读.md:155）
- 适用条款：文档子代理必读 §1（开工先证不是重复造：已 grep 同类件并在第〇节列清）、§2 三件套之溯源（每条判据回指事实源 `文件:行`）、§3.3（写后先 grep 回证再报完成）、§6（守则回执、禁 git 写、禁编译、只新建本件）；总控必读 §13 第 3 条（CI 红期间只派修红单与验收单，本页仅路线设计不派码）；红线：不改 `app/src/**`、不改既有文档 / 脚本、不执行 git 写、不编译；规格未给项列第九节待裁，不自拟。

机器头：
- 被改文件数：1（仅新建本路线文档；零既有代码 / 脚本 / 文档改动）。
- 判据 n/m：本路线不落地机检判据（`check-*` 门禁归后续写码 / 验收单，本单只预告判据口径，见第四节末）。
- 真跑门禁结论：未跑编译 / 未跑单测（文档单红线，禁编译 / 禁 git 写）；`check-onboarding.py` 自检输出见交付回传。
- 未验证项数：10（见第九节）。

## 〇、既有件回源（先证不是重复造，机制 §1）

按文档必读 §1，开工先 `grep -rn` 扫 `docs/` 与 `app/src/` 同类既有件；结论：**导航壳、检索栈、书架浮层、图标资源在仓内均有现役件与历史报告，本路线只定「三槽结构 + 路由契约 + 适配边界」口径，不造第二套槽位枚举、第二套壳态、第二套检索入口或第二套图标族。**

既有件清单（`文件:行`）：

- 规格锚点与历史判定件：
  - `docs/锚点/D25-导航.md:7`：「底部仅 3 Tab：书架 · 发现 · 设置；搜索＝书架页下拉浮层、**禁独立搜索页**；D22 导航图标 4→3 + 设置齿轮；搜索结果查询逻辑仍归 D1~D7」；`docs/锚点/D25-导航.md:29-31`：三条机械判据（三槽清点 / 0 独立搜索入口 / 图标按 3 位配齐）；`docs/锚点/D25-导航.md:38`：无规格项登记（Tab 栏高度、选中态颜色 / 动画、图标尺寸与间距、设置齿轮是否另入口原文未给参数，禁自拟）；`docs/锚点/D25-导航.md:39`：兜底边界（浮层开合书架状态不变；搜索不可用给空态文案禁崩；导航切换不重置既有滚动状态）。
  - `docs/修复-D25-导航三Tab.md:13-21`：旧壳基线（`main_bnv.xml` 4→3、`MainActivity.kt` 槽位常量、三枚 `ic_tab_*` selector 各配 `_e`/`_s` 共 9 个矢量）；`docs/修复-D25-导航三Tab.md:45-49`：深链 / 首页偏好 / 皮肤槽位键 / 返回栈 / 死 Fragment 二阶结论；`docs/修复-D25-导航三Tab.md:58`：反例登记（设置 Tab 复用我的宿主页 vs 直开设置列表，未经 CI / 真机确认）；`docs/修复-D25-导航三Tab.md:62-65`：跨域交接（C1 配置数组、D1~D7 检索流、旧壳清理、D24 壳 Compose 化）。
  - `docs/验收-导航三Tab.md:19`：旧 HEAD `e381a8d1` 快照结论——主壳专用搜索入口已下线，但 `InkSearchActivity` 仍有多条生产可达路径，判据 2 FAIL；`docs/验收-导航三Tab.md:44-47`：13 处生产可达调用点分类；`docs/验收-导航三Tab.md:107-114`：缺陷 N1~N8（含 N3 两套检索栈并行、N5 命名债、N6 齿轮口径冲突、N7 无障碍、N8 夜间观感未验）。**为什么不能直接照搬**：该验收基于旧 HEAD 快照；本路线以 HEAD `d713893` 实测现状为准复核（见下条现役壳），旧报告结论只作历史留档，不充当现行事实。
  - `docs/反思-导航三Tab-D25.md:12-13`：自陈两处发现页卡片跳转检索与浮层本地过滤挂账；`docs/反思-导航三Tab-D25.md:17-19`：跨域调用方、C1 配置数组、旧死 Fragment、无障碍 / IME / 换肤未做；`docs/反思-导航三Tab-D25.md:22`：接手提醒（`menu_my_config` 名实不符、清零结论来自 grep 未经编译、检索归属以 D1~D7 最新规格为准）。
- 现役 Compose 导航壳（HEAD 实测，非旧 XML 壳）：
  - `app/src/main/java/io/legado/app/ui/main/shell/ShellTab.kt:22,25,28`：三槽枚举 `BOOKSHELF / EXPLORE / SETTINGS`，各持标签串资源与双态图标资源；`app/src/main/java/io/legado/app/ui/main/shell/ShellTab.kt:33`：`defaultOrder` 固定顺序书架 → 发现 → 设置；`app/src/main/java/io/legado/app/ui/main/shell/ShellTab.kt:41-45`：`initialTab` 偏好回槽位，未知名 / 损坏偏好回落书架。
  - `app/src/main/java/io/legado/app/ui/main/shell/MainShell.kt:47-53`：`BackHandler` 走 `ShellNavigation.backDecision`；`app/src/main/java/io/legado/app/ui/main/shell/MainShell.kt:61-72`：页面槽 + `ShellBottomBar` 挂载；`app/src/main/java/io/legado/app/ui/main/shell/MainShell.kt:86-100`：槽位转场 fade + 横向微滑，时长 / 弹簧回 MotionSpec 单源。
  - `app/src/main/java/io/legado/app/ui/main/shell/ShellBottomBar.kt:65`：暖金顶线 `InkDivider(GOLD_LINE)`；`app/src/main/java/io/legado/app/ui/main/shell/ShellBottomBar.kt:70`：`SpaceEvenly` 等分；`app/src/main/java/io/legado/app/ui/main/shell/ShellBottomBar.kt:81`：每槽 `weight(1f)`；`app/src/main/java/io/legado/app/ui/main/shell/ShellBottomBar.kt:107`：选中 `brandGold` / 未选中 `brandCopper` 取令牌不内联 hex；`app/src/main/java/io/legado/app/ui/main/shell/ShellBottomBar.kt:114`：竖向 6dp 内边距；`app/src/main/java/io/legado/app/ui/main/shell/ShellBottomBar.kt:126`：图标 `24.dp`；`app/src/main/java/io/legado/app/ui/main/shell/ShellBottomBar.kt:132`：图标标签间距 4dp；`app/src/main/java/io/legado/app/ui/main/shell/ShellBottomBar.kt:137`：标签 `12.sp`；`app/src/main/java/io/legado/app/ui/main/shell/ShellBottomBar.kt:129`：角标仅书架槽。
  - `app/src/main/java/io/legado/app/ui/main/shell/MainShellState.kt:25-27`：`select` 幂等（已在目标槽不切）；`app/src/main/java/io/legado/app/ui/main/shell/MainShellState.kt:33-37`：`switchTab` 越界 / 损坏位置回落书架；`app/src/main/java/io/legado/app/ui/main/shell/MainShellState.kt:42-45`：`rememberSaveable` 存活配置变更。
  - `app/src/main/java/io/legado/app/ui/main/shell/ShellNavigation.kt:25-27`：返回决策纯函数——非书架槽回书架，书架槽退出壳。
  - `app/src/main/java/io/legado/app/ui/main/MainActivity.kt:126,133`：`onCreate` / `onNewIntent` 均 `handleSearchIntent`；`app/src/main/java/io/legado/app/ui/main/MainActivity.kt:140-146`：检索 extras 排队 `ShelfSearchHandoff` 并切回书架槽；`app/src/main/java/io/legado/app/ui/main/MainActivity.kt:152-157`：宿主 `switchTab` 幂等与越界兜底；`app/src/main/java/io/legado/app/ui/main/MainActivity.kt:215-222`：`showDiscovery` 偏好过滤发现槽，槽位集合固定三槽；`app/src/main/java/io/legado/app/ui/main/MainActivity.kt:368-370`：检索 extras 键 `shelfSearchKey / shelfSearchScope`。
- 现役检索浮层与改道链路：
  - `app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfSearch.kt:23`：开合态枚举；`app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfSearch.kt:40-61`：浮层七分区 `HIDDEN / HISTORY_HOT / LOADING / RESULTS / EMPTY / ERROR / OFFLINE`；`app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfSearch.kt:108-144`：分区 → 组件族 / 重试 / 缓存规格表，缺漏直接抛异常；`app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfSearch.kt:156-164`：复用构件符号注册表；`app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfSearch.kt:170-179`：按检索态推导分区；`app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfSearch.kt:214-218`：开合守卫纯函数；`app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfSearch.kt:221-230`：初始态 / 展开保留词 / 收起清词 / 输入落词。
  - `app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfSearchHandoff.kt:34-55`：跨页检索排队单例（后到覆盖先到，取出即清空）；`app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfSearchHandoff.kt:64-80`：`ShelfSearchRouter.openShelfSearch` 拉起 `MainActivity`（singleTop / singleTask 标志）并带 extras；`app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfSearchHandoff.kt:30-32`：冷启单例清空后由 Intent extras 重建兜底。
  - `app/src/main/java/io/legado/app/ui/main/bookshelf/BookshelfScreen.kt:248-261`：浮层状态与 Attach / Detach / Idle 守卫 effect；`app/src/main/java/io/legado/app/ui/main/bookshelf/BookshelfScreen.kt:312,329`：在线 / 离线架页眉放大镜触发；`app/src/main/java/io/legado/app/ui/main/bookshelf/BookshelfScreen.kt:334-357`：浮层挂载、更新词、收起清词分支。
  - 检索栈复用方：`app/src/main/java/io/legado/app/ui/main/search/` 下 16 件（ViewModel / 历史面板 / 热门绑定 / 结果列 / 兜底正文 / 分页编排等族，文件名以现役目录为准）；浮层不在书架包内复制整页检索状态。
  - 现役改道调用点（HEAD 实测，`ShelfSearchRouter.openShelfSearch`）：`app/src/main/java/io/legado/app/receiver/SharedReceiverActivity.kt:59`；`app/src/main/java/io/legado/app/ui/about/ReadRecordActivity.kt:150`；`app/src/main/java/io/legado/app/ui/book/info/BookInfoActivity.kt:937,1131,1145,1160,1174`；`app/src/main/java/io/legado/app/ui/book/source/edit/BookSourceEditActivity.kt:199`；`app/src/main/java/io/legado/app/ui/book/source/manage/BookSourceActivity.kt:143`；`app/src/main/java/io/legado/app/ui/main/explore/ExploreInkFragment.kt:100,210`。
  - Manifest 现状：`app/src/main/AndroidManifest.xml:355` 仅注册正文检索 `SearchContentActivity`（singleTop）；仓内无独立搜索 Activity 注册项。
- 旧壳留档件（物理清退归 B9 旧面清退批次，本单不删）：
  - `app/src/main/res/layout/activity_main.xml:8-27`：旧 ViewPager + `ThemeBottomNavigationVIew` 编排；现役 `MainActivity` 走 Compose `setContent`，不 inflation 该布局。
  - `app/src/main/res/menu/main_bnv.xml:7-18`：旧三槽菜单 XML；`app/src/main/java/io/legado/app/lib/theme/view/ThemeBottomNavigationVIew.kt:36-39`：旧默认图标表三槽映射。
  - 死 Fragment：`app/src/main/java/io/legado/app/ui/main/bookshelf/InkShelfFragment.kt:48`、`app/src/main/java/io/legado/app/ui/main/explore/ExploreFragment.kt:76`、`app/src/main/java/io/legado/app/ui/main/explore/ExploreInkFragment.kt:31`、`app/src/main/java/io/legado/app/ui/main/my/MyFragment.kt:49`、`app/src/main/java/io/legado/app/ui/main/my/MyInkFragment.kt:44`、`app/src/main/java/io/legado/app/ui/main/rss/RssFragment.kt:50`；新壳 `ShellPageSlot` 未实例化旧 Fragment。
- 同体例路线文档（非重复造，仅作版式参照）：`docs/路线-D21-发现页手卷.md`、`docs/路线-D22-图标集.md`、`docs/路线-D24-架构层.md`。

为什么不能直接照搬既有件：旧修复 / 验收件记录的是 XML menu + `FragmentStatePagerAdapter` 旧体系；HEAD 现役壳已 Compose 化为 `shell/` 包枚举 + 状态层 + 纯函数返回决策。本路线在现役壳事实上重述三槽契约，旧报告行号与结论只作历史脉络引用，不回填为现役锚点。

## 一、规格依据（D25 行逐字引用，禁转述）

`docs/问题清单.md:159` D25 行主文（逐字）：

> 「**导航 3 Tab + 搜索下拉**：①底部导航仅 3 Tab=书架·发现·设置；②搜索做书架页下拉浮层，禁独立搜索页（旧 U8 独立搜索入口降级为下拉）；③图标集按 3 导航适配：D22 导航图标 4→3（书架/发现/设置，含设置齿轮），搜索不再占导航图标位。」

`docs/问题清单.md:159` DoD 与归属条件（逐字）：

> 「DoD=底部仅 3 个导航位；搜索入口仅书架页下拉浮层、无独立搜索 Activity 入口；导航图标资源按 3 位配齐（含设置齿轮）。为什么：旧台账 D22 按 4 导航配图、U8 独立搜索页未降级，三处口径对冲；适用条件：只改导航结构与搜索入口形态，搜索结果/去重/历史等逻辑仍归 D1~D7」

`docs/落文-模块契约索引.md:220` D25 行（逐字）：

> 「D25 导航 3 Tab | ui/main/（MainActivity 底部导航 + 书架页下拉浮层） | N-014 / F-13·F-23 | U4 书架·D21 发现·设置·D22 图标 | 底部仅 3 Tab：书架 · 发现 · 设置；搜索＝书架页下拉浮层、**禁独立搜索页**；D22 导航图标 4→3 + 设置齿轮；搜索结果查询逻辑仍归 D1~D7 | 全 UI 入口 | 已立项 🔴；组装：L1-B 界面组装单元 | v1」

`docs/落文-模块契约索引.md:203` U8 搜索行（逐字）：

> 「搜索＝书架页下拉浮层入口，**不独立页**；结果查询逻辑仍归 D1~D7，搜索不再占底部导航位（随 D25 三 Tab）；旧 `InkSearchActivity` 三重载换入口、15 处调用点切换、旧 ui/book/search UI 层 6 类 + 4 资源 + 3 测试拆除，`SearchScope` 保留共用」

冻结口径（逐字回引）：

- `docs/口径冻结-2026-11-24-15点后.md:34`（F-13）：「**F-13 导航 3 Tab**：书架 · 发现 · 设置；搜索做书架页下拉浮层，**禁独立搜索页**。」
- `docs/口径冻结-2026-11-24-15点后.md:53`（F-23）：「**F-23 3 Tab 导航** → 立项 **N-014 → D25**（含搜索下拉、D22 导航图标由 4 改 3 + 设置齿轮）。」
- `docs/落文-规矩总纲.md:319`（P-11）：「**P-11 导航＝底部 3 Tab。** 书架·发现·设置；搜索做书架页下拉浮层，禁独立搜索页 → N-014/D25。」
- `docs/立项-冲突裁决.md:63`：「侧 B：`docs/问题清单.md:139`（D25）「搜索做书架页下拉浮层，禁独立搜索 Activity 入口」；索引同 D25。」；`docs/立项-冲突裁决.md:64`：「裁决：**取书架页下拉浮层**；"无搜索按钮"的意图（禁搜索入口按钮）保留，独立 Search Activity 作废。」；`docs/立项-冲突裁决.md:66`：「风险：浮层不等于无搜索 UI——"跳到底/翻页/热词"的入口必须在浮层里都保留，别把"禁独立页"误读成"砍功能"。」

旧形态留档（已被 F-13 取代，不充当现行依据）：

- `docs/落文-规格切片/切片-13-搜索页与字体.md:7`：「九、搜索页居中一个输入框，无搜索按钮输入框下方一行字（云灰 12sp）："搜书名、作者、或正文中的任意一句"输入时下方渐显结果列表，匹配文字片段用朱砂高亮纯文本列表，不配图」——此为历史附件独立搜索页形态；F-13 订正后搜索收口书架浮层，该页式布局不再回流导航位。
- `docs/落文-原文/落文-原文-04-八项新功能.md` 全文未写底部 Tab 数量（同 `docs/锚点/D25-导航.md:37` 留档口径）；3 Tab 口径出自 `docs/落文-模块契约索引.md:220` 与 `docs/问题清单.md:159`，未发现现行 4 Tab 指令。

相邻行参照：D21 `docs/问题清单.md:155`（发现页手卷，发现槽承载方）；D22 `docs/问题清单.md:156`（导航图标 4→3 适配归属）；D20 `docs/问题清单.md:154`（阅读壳与四套主题，返回链消费方）；U8 `docs/落文-模块契约索引.md:203`（检索栈遗留 7 项随浮层待补）。

## 二、范围判定（归属矩阵）

### 2.1 本路线覆盖（归 D25）

1. 三槽结构：槽位集合（书架 / 发现 / 设置）、固定顺序、可见性过滤口径、槽位标签与图标资源绑定点。
2. 壳内路由：槽位切换的幂等性、配置变更后状态恢复、越界 / 损坏偏好兜底、返回决策（非书架回书架、书架退出）。
3. 搜索入口形态：搜索只占书架页下拉浮层；禁独立搜索页 / 独立搜索 Activity 入口；跨页检索改道到书架浮层的单源路由接口。
4. 图标 4→3 适配边界：三枚导航图标槽位引用关系、搜索图标退出导航位；图标几何 / 色值规范本身归 D22，本单只定槽位接口。
5. 浮层与壳的状态保全边界：浮层开合不重置书架 / 发现滚动状态；检索不可用时空态兜底口径。

### 2.2 归属他单（本路线只写接口边界，不展开实现）

- 检索结果 / 去重 / 历史 / 热门词 / 分页翻页 / 联网书源结果：归 D1~D7（U8 检索栈，`docs/落文-模块契约索引.md:203`；`docs/问题清单.md:159` 适用条件句）。D25 只保证浮层入口与改道链路，不重写检索归约与数据源。
- 发现页手卷内容：归 D21（`docs/路线-D21-发现页手卷.md:115`：发现位承载本手卷，导航结构与搜索下拉归 D25）；本单只交付发现槽位与其可达性。
- 设置页内容：归 B3 设置批次（现役 `ShellPageSlot` 挂载 `B3SettingScreen`，见 `app/src/main/java/io/legado/app/ui/main/shell/ShellPageSlot.kt:37`）；本单不设计设置行卡与偏好项。
- 图标矢量几何 / 双态色值 / 命名规范：归 D22（`docs/路线-D22-图标集.md:181-197`）；本单只引用三枚导航图标资源，不画 path、不定色值。
- 地图壳与专题入口：归 D17 / D18 / D19；地图不从导航开第四槽，入口由发现卡片 / 阅读气泡 / 人物 Sheet 发起（见第八节 8.4）。
- 旧壳物理清退（旧 Fragment / 旧 XML 布局 / 旧菜单 / 旧主题视图类）：归 B9 旧面清退批次，按 A3「先接好新链、验收通过再物理删旧」执行；本单只登记残留面，不删旧件、不留旧格式兼容层。

### 2.3 行内提及但本派单不展开

- 正文内检索 `SearchContentActivity`（`app/src/main/AndroidManifest.xml:355`）：书内查找走独立本包链路，不经导航槽位，D25 不动其路由。
- 设置页内过滤搜索框（`app/src/main/java/io/legado/app/ui/config/b3/B3SettingScreen.kt:105` `InkSearchField`）：设置项本地过滤，属 B3 页面内部构件，与书架检索浮层是两套入口，不得混为一谈。
- 书架分类标签 / 进度环 / 书卡编排：归 U4 书架页（切片-10）；本单只承接书架槽挂载位。

## 三、技术路线（唯一一条，不分叉）

**单源三槽枚举 + 壳态幂等路由 + 检索收口书架浮层 + 跨页改道单源链路。**

1. 槽位集合与顺序只在 `ShellTab` 枚举一处定义：书架 → 发现 → 设置；底栏、页面槽、返回决策、偏好回槽全部从该枚举派生，仓内不存在第二处硬编码槽位表。
2. 壳态只持导航态（当前槽位 / 幂等切换）：书籍、书源、备份、检索结果等业务状态不进壳态对象；切换不起 Activity、不压栈，重复点当前槽不重复入栈。
3. 搜索入口唯一形态＝书架页下拉浮层；任何非书架页发起的全书库 / 单源检索，统一经 `ShelfSearchRouter` 改道回书架槽打开浮层，不 `startActivity` 独立搜索页。
4. 导航图标随三槽枚举绑定双态资源；搜索不占导航图标位；第四槽在结构上不可增设（无枚举值、无菜单位、无适配器分支）。

路线不分叉的理由：D25 行已把槽位集合（书架 / 发现 / 设置）、搜索形态（书架浮层）、禁独立页三项写死（`docs/问题清单.md:159`；F-13 `docs/口径冻结-2026-11-24-15点后.md:34`）；任何分叉（另设第四槽、另起独立搜索页、另造一套槽位表）都会再造第二个导航真值源，与单源取舍同向（参 `docs/路线-D22-图标集.md:88` 对图标单套体系的取舍理由）。

## 四、清单契约（三槽 / 图标 / 浮层构件）

### 4.1 三槽清单表（语义标签照抄 D25 行；现役资源锚点回引 HEAD 实测）

| 槽位枚举 | 标签串资源 | 未选中图标 | 选中图标 | 页面挂载槽（现役） | 备注 |
|---|---|---|---|---|---|
| `BOOKSHELF` | `R.string.bookshelf` | `app/src/main/res/drawable/ic_tab_bookshelf_e.xml` | `app/src/main/res/drawable/ic_tab_bookshelf_s.xml` | 书架批次挂载位（现役 `ShellPageSlot` 占位待 U4 接线） | 角标仅此槽落点（`app/src/main/java/io/legado/app/ui/main/shell/ShellBottomBar.kt:129`） |
| `EXPLORE` | `R.string.discovery` | `app/src/main/res/drawable/ic_tab_discover_e.xml` | `app/src/main/res/drawable/ic_tab_discover_s.xml` | 发现批次挂载位（现役占位待 D21 接线） | `showDiscovery=false` 时整槽隐藏（`app/src/main/java/io/legado/app/ui/main/MainActivity.kt:215-222`） |
| `SETTINGS` | `R.string.setting` | `app/src/main/res/drawable/ic_tab_settings_e.xml` | `app/src/main/res/drawable/ic_tab_settings_s.xml` | `app/src/main/java/io/legado/app/ui/main/shell/ShellPageSlot.kt:37` → `B3SettingScreen` | 造型口径冲突见第九节 F-1 |

- selector 槽位：`app/src/main/res/drawable/ic_tab_bookshelf.xml`、`app/src/main/res/drawable/ic_tab_discover.xml`、`app/src/main/res/drawable/ic_tab_settings.xml`，`state_checked=false/true` 分别指 `_e` / `_s`（现役形态；tint 单套与 selector 双文件的取舍归 D22 F-3，本单不代裁）。
- 计数口径：底部导航位清点为 3；发现槽被偏好隐藏时可见位降为 2，但槽位定义集合仍是 3，不存在「更多」「我的」「画板」「RSS」第四 / 第五槽（旧清零结论见 `docs/修复-D25-导航三Tab.md:28`；现役枚举 `app/src/main/java/io/legado/app/ui/main/shell/ShellTab.kt:22-28`）。

### 4.2 搜索入口契约

- 唯一入口：书架页页眉放大镜 → 下拉浮层（`app/src/main/java/io/legado/app/ui/main/bookshelf/BookshelfScreen.kt:312,329` 触发；`app/src/main/java/io/legado/app/ui/main/bookshelf/BookshelfScreen.kt:334-357` 挂载）。
- 禁口：无独立搜索 Activity 入口；底栏无搜索位；发现页头部独立搜索入口已下线（旧结论 `docs/修复-D25-导航三Tab.md:18`；现役 `ExploreInkFragment` 卡片预填词走改道路由，不再跳独立页）。
- 跨页改道：发起页只调 `ShelfSearchRouter.openShelfSearch(context, key, scope)`（`app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfSearchHandoff.kt:73-80`）；路由单源，禁止各页面自行 `startActivity` 搜索页。
- 浮层构件族：历史 / 热门面板、加载指示、结果列表、空 / 错 / 离线兜底分别复用 `ui/main/search/` 既有族（注册表 `app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfSearch.kt:156-164`）；分区规格七项穷举在册，新增分区必须先补 `bodySpecs` 表。

### 4.3 清单纪律

- 漏项即不合格：三槽标签逐字为「书架」「发现」「设置」（`docs/锚点/D25-导航.md:29`）；规格未给的槽位几何 / 动画参数不进本表自拟（第九节 F-3 / F-4）。
- 表内现役行号取自 HEAD `d713893` 工作树；若后续壳批次接线移动文件，锚点随新实现回填，本单不凭旧报告快照写行号。
- 检索能力不随入口收口而砍：翻页 / 热词 / 跳到底等入口在浮层内保留（`docs/立项-冲突裁决.md:66`）；能力缺口归 D1~D7 排期，不在 D25 判失败。

### 4.4 验收口径预告（写码 / 验收单落地时对照，本单不代验收）

- 底部导航位清点 = 3，标签逐字「书架 / 发现 / 设置」，无第四个导航位；可 grep 枚举值与菜单 / 适配器分支。
- 搜索入口仅书架浮层；仓内主壳包无独立搜索 Activity 可达路径；外部分享 / 书详情 / 书源等跨页检索全部经改道路由。
- 三枚导航图标资源在位且被槽位枚举引用；搜索图标不占导航位。
- 壳态幂等：重复点当前槽不压栈；越界位置 / 损坏偏好回落书架；配置变更后当前槽不丢。
- 浮层开合不重置书架 / 发现滚动状态；空词 / 无命中 / 断网 / 检索失败各有兜底文案，不崩、不白屏。

## 五、实现要点与主题适配

### 5.1 槽位单源与顺序（为什么：防第二处硬编码漂移）

- 槽位枚举是唯一真值：标签、双态图标、顺序集中在 `ShellTab`；底栏 `ShellBottomBar`、页面槽 `ShellPageSlot`、返回决策 `ShellNavigation` 均消费枚举，不各自维护槽位表。
- 顺序口径 P-11：书架 → 发现 → 设置（`docs/落文-规矩总纲.md:319`；`app/src/main/java/io/legado/app/ui/main/shell/ShellTab.kt:33`）；新增槽位必须先改枚举，禁止在底栏或适配器私插分支。
- 适用条件：本单只约束主壳三槽；阅读页 / 地图壳 / 专题宿主内的 Tab（如马克思三 Tab、党史四 Tab）是页内分段，不进主壳枚举。

### 5.2 壳态与恢复（为什么：导航态与业务态分离，避免壳态膨胀）

- 壳态对象只持当前槽位（`app/src/main/java/io/legado/app/ui/main/shell/MainShellState.kt:17-27`）；书籍进度、朗读状态、检索词、书源列表留在各自业务域 / ViewModel，不进壳态。
- 幂等切换：`select` 仅在目标不同槽时更新（`app/src/main/java/io/legado/app/ui/main/shell/MainShellState.kt:25-27`）；宿主 `switchTab` 越界回落书架（`app/src/main/java/io/legado/app/ui/main/shell/MainShellState.kt:33-37`；`app/src/main/java/io/legado/app/ui/main/MainActivity.kt:152-157`）。
- 配置变更存活：当前槽位经 `rememberSaveable` 恢复（`app/src/main/java/io/legado/app/ui/main/shell/MainShellState.kt:42-45`）；进程死亡后由偏好 `initialTab` 兜底，不依赖裸静态变量。

### 5.3 底栏视觉与令牌（为什么：颜色 / 几何走组件令牌，禁内联裸 hex）

- 底栏磨砂墨底 + 暖金顶线（`app/src/main/java/io/legado/app/ui/main/shell/ShellBottomBar.kt:62-65`）；选中暖金 `brandGold`、未选中暗铜 `brandCopper` 取 `ComponentTokens`（`app/src/main/java/io/legado/app/ui/main/shell/ShellBottomBar.kt:107`），不在底栏内联色值。
- 按压泛朱砂覆盖由 `rememberInkGesture` 快照解析，回落时长随 reduce-motion 归零（`app/src/main/java/io/legado/app/ui/main/shell/ShellBottomBar.kt:96-105`）；不用 Material 涟漪默认组件（美学禁区同 D22 §3.3）。
- 现役几何（图标 24dp、标签 12sp、间距 4dp、竖向 6dp，`app/src/main/java/io/legado/app/ui/main/shell/ShellBottomBar.kt:114,126,132,137`）是现役实现值，不是规格给定值；规格未给栏高 / 间距参数，不自拟 dp/sp（第九节 F-3）。

### 5.4 转场动效单源（为什么：曲线 / 时长不进组件私货）

- 槽位转场 fade + 横向微滑，时长与弹簧参数回 `motionDurationMs` / `springSpecFor` 的 PANEL 档（`app/src/main/java/io/legado/app/ui/main/shell/MainShell.kt:86-100`）；壳内不自造 stiffness / damping / tween 时长，reduce-motion 下时长归零、弹簧拉满。
- 适用条件：动效只服务槽位切换；页面内手卷滑动、卡片 stagger 时序归 D21，不在本单口径。

### 5.5 返回决策（为什么：纯函数可单测，不触 Android 框架）

- `ShellNavigation.backDecision` 纯函数：书架槽 → 退出壳（宿主 Activity 做双击间隔判定，`app/src/main/java/io/legado/app/ui/main/MainActivity.kt:202-213`）；其余槽 → 回书架槽（`app/src/main/java/io/legado/app/ui/main/shell/ShellNavigation.kt:25-27`）。
- 回书架只切槽位，不起 Activity、不压栈；阅读页 / 地图壳等压栈页面的返回由其自身 `finish` 链路承接，壳返回决策不干预二级页面栈。

### 5.6 检索改道链路（为什么：跨页检索收口单一入口，防旧独立页回流）

1. 发起页调 `ShelfSearchRouter.openShelfSearch(context, key, scope)`；路由排队 `ShelfSearchHandoff` 单例（后到覆盖先到），拉起 `MainActivity` 带 extras（`app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfSearchHandoff.kt:73-80`）。
2. `MainActivity.handleSearchIntent` 消费 extras：有词 / 有范围即排队并切回书架槽（`app/src/main/java/io/legado/app/ui/main/MainActivity.kt:140-146`）；`onNewIntent` 同链路（`app/src/main/java/io/legado/app/ui/main/MainActivity.kt:130-133`）。
3. 书架槽页面挂载后消费排队请求，打开浮层并回填初始词 / 作用域（`app/src/main/java/io/legado/app/ui/main/bookshelf/InkShelfFragment.kt:77` 现役投递位；槽位未接线期间请求滞留单例，不丢不崩，见第八节 8.8）。
4. 冷启兜底：进程死亡后单例清空，外部唤起靠 Intent extras 重建请求（`app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfSearchHandoff.kt:30-32`）；不把检索请求挂在易失静态字段上。

### 5.7 主题适配与无障碍缺口（为什么：深底可辨度必须有兜底，禁空白槽）

- 四套阅读主题（纸白 / 护眼 / 暗色 / 纯黑，D20 `docs/问题清单.md:154` ②）与主壳配色是否同源现役未串（旧验收 N8，`docs/验收-导航三Tab.md:114`）；未选中暗铜在纯黑深底上的可辨度须由主题令牌派生兜底色，不得回退裸灰或渲染成空白图标位。
- 无障碍：底栏图标 / 标签 / 浮层输入框的 semantics 标签现役缺口（旧验收 N7，`docs/验收-导航三Tab.md:113`）；本路线登记挂账，归后续壳 / 组件单补，不自造标签文案。

## 六、4→3 导航映射

### 6.1 槽位映射表

| 旧导航 4（D22 行旧口径，`docs/问题清单.md:156` 括注前） | 适配后 3（D25 现行口径） | 图标资源 | 去向说明 |
|---|---|---|---|
| 书架 | 书架 `BOOKSHELF` | `ic_tab_bookshelf`（`_e` / `_s` + selector） | 保留；浮层搜索的宿主槽 |
| 发现 | 发现 `EXPLORE` | `ic_tab_discover`（`_e` / `_s` + selector） | 保留；D21 手卷承载槽 |
| 搜索 | （退出导航位） | `ic_search` 类资源转书架浮层内使用，不占导航图标槽 | 禁独立搜索页；跨页检索走改道浮层 |
| 设置 | 设置 `SETTINGS` | `ic_tab_settings`（`_e` / `_s` + selector） | 保留；造型口径冲突 F-1 待裁 |

### 6.2 接口边界

- 对 D22：D25 交付三槽位的图标绑定点与「搜索不占导航位」口径；图标矢量规范、双态色值、命名归 D22（`docs/路线-D22-图标集.md:192-197`）。旧导航族 `ic_bottom_*`、person / paint / rss_feed 已清零口径不得回流（`docs/修复-D25-导航三Tab.md:20,26`）。
- 对 D21：发现槽承载手卷；D21 卡片跳转契约（`OpenMap` / `OpenPerson` / `OpenArtifact` 等冻结动作）不变，导航层只保证发现槽可达与可见性过滤。
- 对 U4 书架：书架槽挂载书架页与下拉浮层；浮层状态机与检索栈复用边界见 §4.2 / §5.6。
- 对 U8 / D1~D7：检索结果、去重、历史、热门、分页、联网逻辑归检索栈；D25 不改其 ViewModel 与归约规则。
- 深链 / 快捷方式：现役仅书架快捷方式，无搜索快捷方式（旧结论 `docs/修复-D25-导航三Tab.md:45`）；皮肤槽位键保持 `bookshelf / home / settings`，第三槽改名不影响旧皮肤包取图（`docs/修复-D25-导航三Tab.md:47`）；命名债 `menu_my_config` 是否改 `menu_settings` 归旧壳清退单一并裁决（F-7）。

### 6.3 待裁冲突（不自行改规格）

- **设置造型**：D25 行③、`docs/落文-模块契约索引.md:220`、F-23 写「设置齿轮」；现役落地矢量为两竖线 + 顶端圆点（`app/src/main/res/drawable/ic_tab_settings_e.xml` 路径：左线 x=10 y=8→18、右线 x=15 y=6→18、顶端各一圆点 r=1；selector 注释 `app/src/main/res/drawable/ic_tab_settings.xml:2` 明示非齿轮）。两口径对冲，回传总控裁定；裁定前不画齿轮、不改现役圆点造型（同 D22 F-2 登记，`docs/路线-D22-图标集.md:201`）。

## 七、跨域参照（采纳 / 不采纳理由）

### 7.1 Material BottomNavigationView 标准三槽范式

- **采纳**：三槽等分、标签常驻可见、图标 + 标签纵向排列的基础信息架构；槽位选中 / 未选中双态区分。
- **不采纳**：Material 默认红蓝配色、默认 ripple 涟漪、默认组件外观（美学禁区：禁 Material 色值与默认组件，`docs/落文-模块契约索引.md:150` 口径同 D22 §3.3）；现役旧视图类 `ThemeBottomNavigationVIew` 属留档件，新壳不回流该实现。

### 7.2 ViewPager + Fragment 旧编排体系

- **参照要点**：旧壳以 ViewPager 适配器按位置实例化 Fragment；新壳以 Compose `AnimatedContent` 按枚举槽位切页面。
- **采纳**：位置 → 槽位的映射思路、适配器三分支穷举的纪律；**不采纳**：旧 `FragmentStatePagerAdapter` 编排与旧 Fragment 复用。新壳槽态由 `MainShellState` 持有，旧 ViewPager / 死 Fragment 物理清退归 B9（§2.2）。

### 7.3 独立搜索 Activity 单页模式

- **参照要点**：历史附件曾给居中输入框独立搜索页式（`docs/落文-规格切片/切片-13-搜索页与字体.md:7`）；F-13 裁决取书架浮层（`docs/立项-冲突裁决.md:64`）。
- **采纳**：输入即查、片段朱砂高亮、纯文本结果列表等浮层内交互构件；**不采纳**：独立 Activity 承载整页搜索。任何「把搜索放回底栏按钮或独立页」的回流都违反 F-13；浮层内保留翻页 / 热词 / 跳到底入口，避免禁独立页被误读成砍功能（`docs/立项-冲突裁决.md:66`）。

### 7.4 深链 / 快捷方式 / 皮肤槽位键

- **采纳**：槽位键与皮肤取图解耦的做法——槽位改名不动旧皮肤包映射；书架快捷方式保留，不设搜索快捷方式。
- **不采纳**：为旧第四槽（画板 / RSS / 我的）保留别名槽位或兼容分支；新逻辑接好后旧入口直接清退，不留旧格式兼容层（项目规矩：及时清理废旧代码）。

## 八、二阶 / 三阶影响（必须推演，不许略）

### 8.1 对 D21 发现页入口（二阶）

- 发现槽是手卷的唯一主壳入口；`showDiscovery=false` 时发现槽整槽隐藏，手卷随之无主壳可达口（`app/src/main/java/io/legado/app/ui/main/MainActivity.kt:217-220`）。规格未给偏好隐藏后手卷的非导航回退路径，登记待裁（F-6）；迂回口径：隐藏期间 D21 数据编排照常落地，不删卡片族，待规格回填可达性。
- 发现页卡片预填词检索现役已改道 `ShelfSearchRouter`（`app/src/main/java/io/legado/app/ui/main/explore/ExploreInkFragment.kt:100,210`）；二阶咬合：改道链路依赖书架槽消费请求，若 U4 书架接线滞后，发现卡片检索落点须有滞留兜底（见 8.8）。
- 三阶：后续新增专题入口（名物 / 战役 / 新标签）只进发现页手卷内部，不得占用第四导航槽；导航槽位评审须复核旧 4 导航口径不回流。

### 8.2 对 D20 / D15 阅读页返回（二阶）

- 阅读页 / 书详情压栈于主壳之上；`finish` 后回到壳内此前选中槽位，壳态不翻页、不重置书架滚动（`docs/锚点/D25-导航.md:39` 兜底口径）。返回决策纯函数只判主壳层级，不干预阅读页二级栈。
- D15 人物入口在书详情页「人物」与阅读页气泡（`docs/问题清单.md:144` ⑤），不经导航槽；D20 横排阅读复用分页引擎横排模式，不开新布局（`docs/路线-D20-现代文学横排阅读.md:95,149`），导航层不为其增设入口。
- 二阶风险：若阅读页退出后壳态被误重置到书架槽，已选发现 / 设置槽位丢失；现役 `rememberSaveable` + 偏好兜底已覆盖配置变更，进程死亡场景待真机 / CI 验（第九节 F-9）。
- 三阶：四套主题切换不改槽位结构；主题色令牌派生须保证底栏双态图标在暗色 / 纯黑下可辨（§5.7）。

### 8.3 对 D22 图标引用（二阶）

- 三枚导航图标被 `ShellTab` 枚举直接引用（`app/src/main/java/io/legado/app/ui/main/shell/ShellTab.kt:22,25,28`）；图标双态切换随枚举选中态解析。新增 / 更换导航图标须同步枚举资源槽，禁止底栏私换图标。
- F-1 造型冲突未裁前，图标族不为设置槽扩画第二枚造型；selector 双文件与 tint 单套的取舍归 D22 F-3，本单不代裁。
- 三阶：D28 扩编图标进其他业务域，不占导航三槽位；导航图标清单评审须与 D22 单源命名表对齐，不另立导航命名子集。

### 8.4 对 D17 地图壳入口（二阶）

- 地图入口由发现卡片（地图 / 世界标签）、阅读页地名气泡、人物 Sheet「一生行迹」、书架长按「本书地理」等发起（D17 F-11 六主 + 二附 + 专题联动，`docs/问题清单.md:150`）；导航层不设地图槽，`PlaceMapActivity` 为独立宿主 Activity。
- 咬合面：地图前台期间阅读 `onDraw` 让位归 D24 GPU 不竞争约束（`docs/路线-D24-架构层.md:148-167`）；D25 路线不重复实现绘制抑制，只保证地图从既有入口可达、不从第四槽进入。
- 三阶：地图 / 地球仪 / 天球星空同为 D17 单壳多视图（索引 D17 行），视图切换在壳内完成，不随视图增多加导航位。

### 8.5 对 D1~D7 检索流的并行风险（二阶）

- 浮层复用 `ui.main.search` 检索栈（ViewModel / 历史 / 热门 / 归约 / 分页）；旧验收 N3 登记两套检索栈并行风险（`docs/验收-导航三Tab.md:109`）。D1~D7 落地历史 / 热门 / 分页 / 去重后，浮层必须回接同一检索状态，不得在书架包内复制第二套整页状态。
- 二阶边界：检索归约、数据源、翻页加载更多归检索栈；D25 只维护浮层开合态与分区推导（`app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfSearch.kt` 纯 JVM 层），不碰网络请求与 DAO 流。

### 8.6 旧壳清退与兼容层（二阶）

- 旧 Fragment / 旧布局 / 旧菜单 / 旧主题视图类为留档残留（§〇 清单）；清退前提是新壳三槽与书架 / 发现 / 设置页面全部接线验收通过（A3 先接后删）。
- 清退时须同步复核：皮肤槽位键映射、快捷方式、`arrays.xml` 首页选项死项（旧验收 N4，`docs/验收-导航三Tab.md:110`）、`menu_my_config` 命名债（N5）；不留旧入口别名分支。
- 三阶：旧壳清退后，仓内 grep 不得再命中旧 `ic_bottom_*` 命名与旧菜单 id；防止清退批次把新壳枚举一并误删。

### 8.7 维护成本（二阶）

- 收口点集中在四处：`ShellTab` 枚举、`MainShellState` 壳态、`ShellNavigation` 返回纯函数、`ShelfSearchRouter` 改道单源。改动槽位结构须跨 D21（发现槽）、D22（图标）、U4（书架槽）、U8（浮层）回归。
- 代价：槽位增删是跨面改动，评审须过枚举 / 底栏 / 页面槽 / 返回决策 / 图标引用五点；收益是导航真值唯一，业务页不各自解析槽位表。

### 8.8 反例 / 边界与迂回（禁降级、禁空白态）

- **空数据 / 空书架 + 关键词**：浮层落无命中空态文案，返回空列表不崩（现役纯函数兜底口径 `docs/验收-导航三Tab.md:70`）；空词回落全量 / 引导态。
- **断网 / 离线**：浮层走离线分区，本地缓存 + 离线文案 + 可重试入口，不发网络请求（`app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfSearch.kt:59-60,139-143`）；核心书架与已缓存内容可用。
- **冷启外部分享唤起**：单例已死时由 Intent extras 重建检索请求，不依赖单例存活（`app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfSearchHandoff.kt:30-32`）；extras 缺词缺范围时不落检索态。
- **偏好损坏 / 越界槽位**：`initialTab` 与 `switchTab` 均回落书架槽（`app/src/main/java/io/legado/app/ui/main/shell/ShellTab.kt:41-45`；`app/src/main/java/io/legado/app/ui/main/shell/MainShellState.kt:33-37`），不落空白页。
- **书架槽未接线时检索请求到达**：请求滞留 `ShelfSearchHandoff` 单例，书架批次挂载后消费；期间不弹空白浮层、不丢请求。
- **重复点当前槽**：幂等判定不触发切换、不起 Activity、不压栈（`app/src/main/java/io/legado/app/ui/main/shell/MainShellState.kt:25-27`）。
- **低端机 / 帧率掉线**：转场与按压回落随 reduce-motion 归零；不靠减粒子 / 降画质绕过动效约束（同 D24 §八 离线口径）。
- **发现槽偏好隐藏**：可见位 2 个，剩余两槽等分布局不溢出；隐藏 / 恢复不改变槽位枚举集合。
- **检索改道竞态**：后到请求覆盖先到（同一时刻只服务最新一次入口点击，`app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfSearchHandoff.kt:41-47`）；序号自增防重复请求被旧 effect 吞掉。

## 九、未验证 / 待裁清单（规格未给项，禁自拟）

1. **F-1 设置图标造型冲突**：「设置齿轮」（`docs/问题清单.md:159` ③；`docs/落文-模块契约索引.md:220`；`docs/口径冻结-2026-11-24-15点后.md:53`）vs 两竖线 + 顶端圆点现役落地（`app/src/main/res/drawable/ic_tab_settings_e.xml`；`app/src/main/res/drawable/ic_tab_settings.xml:2`）。裁定前不画齿轮、不改现役造型；归属总控规格裁决。
2. **F-2 搜索常设去处**：规格只定搜索＝书架页下拉浮层、禁独立页；未给除浮层外是否保留常设搜索按钮位（底栏 / 页眉以外）。现役仅书架页眉放大镜触发；其他常设位置不自拟，待规格回填。
3. **F-3 Tab 栏几何参数**：栏高、图标尺寸 / 槽间距、标签字号与字距、槽内边距，原文未给（`docs/锚点/D25-导航.md:38`）；现役 Compose 壳实测 24dp 图标 / 12sp 标签 / 4dp 间距 / 6dp 竖向内边距属现役实现，不充当规格值；不自拟 dp/sp。
4. **F-4 槽位转场动画参数**：fade / 横向微滑的时长、弹簧 stiffness / damping、easing 曲线规格未给；现役回 MotionSpec PANEL 档，具体数值待规格或动效单回填，壳内不自造曲线。
5. **F-5 设置槽页面形态**：规格未写明设置 Tab 直开设置列表还是复用宿主页；现役挂 `B3SettingScreen`（`app/src/main/java/io/legado/app/ui/main/shell/ShellPageSlot.kt:37`），旧反例见 `docs/修复-D25-导航三Tab.md:58`；形态归属待裁，本单不代定。
6. **F-6 发现槽偏好隐藏口径**：`showDiscovery=false` 降为两 Tab 是否符合规格、隐藏后手卷的非导航可达回退路径，规格未明示；现役保留过滤口径，待裁。
7. **F-7 旧壳命名债与清退面**：`menu_my_config` id 名实不符（实为设置槽），改名须同步皮肤槽位键；旧 Fragment / 旧布局 / 旧菜单 / 旧主题视图类的物理清退归 B9 批次，本单只登记不删；`arrays.xml` 首页 `rss / my` 死项归属 C1 配置域（`docs/修复-D25-导航三Tab.md:62`）。
8. **F-8 夜间 / 暗色浮层观感**：书架域配色现役固定浅色令牌，暗色 / 纯黑主题下浮层遮罩、面板、文字与未选中图标可辨度未真机验证（旧验收 N8）；夜间色值派生路径待主题单核。
9. **F-9 进程死亡后的槽位与检索请求恢复**：配置变更存活已有 `rememberSaveable` 口径；进程死亡后槽位回落偏好、检索请求靠 extras 重建，两条链路未经真机 / CI 实测；冷启场景待验。
10. **F-10 索引刷新**：按文档必读 §5，本件落盘后 `docs-index.py` / `mechanism-index.py` 刷新归收口单执行；本单不操作索引、不跑索引脚本。

## 十、回写与红线复核

- 本件为 D25 路线输入附件；实施派单以本件第三节路线、第四节清单契约为准，分歧回传总控，不自行改路线。
- 红线复核：本路线零代码、零脚本、零既有文档改动；未改 `app/src/**`；未执行 git add / commit / push；未编译、未跑单测；A5 冻结签名零改动；业务页面不因本路线改逻辑。
