# 接线 DXR：剩余 42 个 dialog_*.xml 宿主切 Compose 并清退 XML

## 概览

- 交付引用：`refs/heads/integ/DXR`；父提交开工实测 `git rev-parse main` =
  `9309f0e5a30d738040ed0851cf53fc50cff39cbe`（`commit-tree -p 9309f0e5`，单父提交）。
- 盘点基线：`git ls-tree -r --name-only main app/src/main/res/layout/ | grep dialog_` 共 43 个命中；
  其中 `switch_video_dialog_item.xml` 为 GSY 视频列表条目（adapter item，归属 video/switch 族），
  不在本批弹窗清退范围；余 **42 个** `dialog_*.xml` 即本单台账对象。
- 组件基线：D1/D2/D3 已在 `app/src/main/java/io/legado/app/ui/components/dialog/` 及各域
  `*Panel.kt` 落地弹窗组件/面板（状态数据类 + 回调 lambda 形参），本单做「宿主接组件 → 四扫 → 删 XML」。
- 本批实际落地（A 类，已接已删）：4 件——漫画墨水屏阈值、漫画颜色滤镜、漫画页脚配置、翻页键自定义。
- 其余 38 件：B 类（组件已存在、宿主待接）35 件；C 类（无对应组件，需新建）2 件——
  `dialog_simulated_reading.xml`、`dialog_tip_config.xml`；残留特例 1 件
  `dialog_highlight_underline.xml`：主链宿主 `UnderlineEditDialog.kt` 已是 Compose，旧 XML 仅被测试源文断言钉住。
  （4 + 35 + 2 + 1 = 42）
- 纪律：禁本地编译；不 checkout/worktree/merge/reset/rm（`rm -f` 仅限派单口径临时索引）；
  不动 `refs/heads/main`、不 push；不改排版引擎；不留「旧 XML + 新组件」双轨。

## 一、分类口径

- **A 类**：Compose 组件已存在，宿主本批切到 `ComposeView.setContent { 组件(state, onAction) }`，
  状态由宿主真实数据装配、回调接到真实动作；四扫干净后删 XML。
- **B 类**：Compose 组件已存在，宿主仍是旧 ViewBinding/AlertDialog 链，本批登记待接；
  宿主未接之前**不删 XML**（先接好再删旧，避免双轨与编译红）。
- **C 类**：D1/D2/D3 未造对应组件，需按规格新建「状态 + 回调」组件，再接宿主、删 XML。
- **残留特例**：主链已 Compose，旧 XML 仅测试钉住，随测试断言迁移后清退。

## 二、逐条台账（42 件）

### A 类 · 本批已接已删（4 件）

| # | XML | 对应组件/面板 | 宿主 | 状态来源 | 四扫结论 | 钉住测试处理 |
| --- | --- | --- | --- | --- | --- | --- |
| 19 | `dialog_manga_color_filter.xml` | `ui/book/manga/config/MangaColorFilterPanel.kt`（`MangaColorFilterConfig` + `onChange` 副本回写） | `ui/book/manga/config/MangaColorFilterDialog.kt` | `AppConfig.mangaColorFilter` GSON 反序列化快照；滑杆拖动回写快照并回调 `updateColorFilter`，关闭落库 | R.layout 零命中（旧 `DialogMangaColorFilterBinding` 仅本宿主引用）；include 零；Manifest 零；测试源文零引用 | 无钉住测试；未删断言、未 @Ignore |
| 20 | `dialog_manga_epaper.xml` | `ui/book/manga/config/MangaEpaperPanel.kt`（`threshold: Int` + `onChange`） | `ui/book/manga/config/MangaEpaperDialog.kt` | `AppConfig.mangaEInkThreshold` 初值；拖动回调 `updateEepaper`，关闭落库 | R.layout 零命中（旧 `DialogMangaEpaperBinding` 仅本宿主）；include 零；Manifest 零；测试零 | 无钉住测试 |
| 21 | `dialog_manga_footer_setting.xml` | `ui/book/manga/config/MangaFooterSettingPanel.kt`（`MangaFooterConfig` + `onChange` 副本回写） | `ui/book/manga/config/MangaFooterSettingDialog.kt` | `AppConfig.mangaFooterConfig` GSON 反序列化快照；勾选/单选变更回写快照并 `postEvent(EventBus.UP_MANGA_CONFIG)`，关闭落库 | R.layout 零命中（旧 `DialogMangaFooterSettingBinding` 仅本宿主）；include 零；Manifest 零；测试零 | 无钉住测试 |
| 24 | `dialog_page_key.xml` | `ui/book/read/config/PageKeyPanel.kt`（`PageKeyState(prev,next)` + 变更/重置/取消/确定回调） | `ui/book/read/config/PageKeyDialog.kt`（`Dialog(context)` 子类，对外构造与 `.show()` 口径逐字保留） | 偏好 `PreferKey.prevKeys` / `PreferKey.nextKeys` 初值；重置清空两槽；确定写回偏好后 dismiss | R.layout 零命中（旧 `DialogPageKeyBinding` 仅本宿主）；include 零；Manifest 零；测试零 | 无钉住测试 |

> A 类二阶说明：三件漫画宿主由 `BaseDialogFragment(R.layout…)` 改为 `DialogFragment()` + `ComposeView`，
> 保留 `onStart` 去 dim 背景与 `setLayout` 尺寸；`Callback` 接口签名不变，`ReadMangaActivity` 实现点无需改。
> `PageKeyDialog` 保留 `Dialog(context)` 壳；旧物理按键「逗号自动补全」为旧平台输入框定制行为，
> Compose 输入槽接管录入，该遗留键位拼接口径随旧链退役（帧与规格以新面板为准）。

### B 类 · 组件已存在、宿主待接（35 件）

> 四扫共性：R.layout / Binding 命中即下表宿主；跨布局 `<include>` 对弹窗族零命中（`dialog_toc_regex.xml` 内
> `<include layout="@layout/view_search"/>` 为公共搜索条，非弹窗互引）；Manifest 零引用；
> 钉住测试见末列，未接宿主前 XML 保留。

| # | XML | 对应组件/面板 | 宿主 | 状态来源 / 回调归宿 | 钉住测试 |
| --- | --- | --- | --- | --- | --- |
| 1 | `dialog_auto_read.xml` | `components/dialog/AutoReadDialog.kt`（`AutoReadState`） | `ui/book/read/config/AutoReadDialog.kt` | 语速取 `ReadBookConfig.autoReadSpeed`；回调目录/主菜单/设置/停止/语速/关闭 | 无 XML 源文钉住 |
| 2 | `dialog_book_change_source.xml` | `components/dialog/ChangeBookSourceDialog.kt`（`BookSourceState`/`SourceRowUi`） | `ui/book/changesource/ChangeBookSourceDialog.kt` | VM 启用书源流 + 过滤关键字；回调行点选/过滤/回顶/回底/回跳当前源/关闭 | 无 XML 源文钉住（`ChangeSourceToolbarLayoutTest` 为工具条契约，非本 XML 结构断言） |
| 3 | `dialog_book_group_edit.xml` | `components/dialog/GroupEditDialog.kt`（`GroupEditState`） | `ui/book/group/GroupEditDialog.kt` | `BookGroup` 实体回显；回调名称/封面选清/排序/下拉刷新/仅读已读/删除/取消/确定 | 无 |
| 4 | `dialog_book_group_picker.xml` | `components/dialog/GroupSelectDialog.kt`（`GroupSelectState`/`GroupRowUi`） | `ui/book/group/GroupSelectDialog.kt` | 分组清单（位掩码合并）；回调勾选/行编辑/添加/拖拽排序/取消/确定 | 无 |
| 5 | `dialog_book_memo.xml` | `components/dialog/BookMemoDialog.kt`（`BookMemoState`） | `ui/widget/dialog/BookMemoDialog.kt` | Book 备忘正文/草稿/更新时间；回调关闭/编辑/保存/取消编辑/清空/草稿变更 | 无 |
| 6 | `dialog_change_cover.xml` | `components/dialog/ChangeCoverDialog.kt`（`ChangeCoverState`/`CoverRowUi`） | `ui/book/changecover/ChangeCoverDialog.kt` | VM 封面网格 + 搜索加载态；回调点选封面/开始停止搜索/关闭 | 无 |
| 7 | `dialog_chapter_change_source.xml` | `components/dialog/ChangeChapterSourceDialog.kt`（`ChapterSourceState`/`ChapterSourceRowUi`/`TocRowUi`） | `ui/book/changesource/ChangeChapterSourceDialog.kt` | VM 源列表 + 目录面板流；回调返回/过滤/行点选/回顶回底/回跳/目录显隐/目录行点选/批量三键 | 无 |
| 8 | `dialog_code_view.xml` | `components/dialog/CodeViewDialog.kt`（`CodeViewState`/`CodeMenuActionUi`） | `ui/widget/dialog/CodeDialog.kt` | 代码文本/只读态/预览勾选/位置进度；回调位置/预览/代码变更/菜单动作/关闭 | 无 |
| 9 | `dialog_content_edit.xml` | `components/dialog/ContentEditDialog.kt`（`ContentEditState`/`ContentEditMenuActionUi`） | `ui/book/read/ContentEditDialog.kt` | 正文/搜索栏/位置进度/加载态；回调正文/搜索词/正则/忽略大小写/上下条/关搜索/位置/菜单/关闭 | 无 |
| 10 | `dialog_custom_group.xml` | `components/dialog/CustomGroupDialog.kt`（`CustomGroupState`） | `ui/association/ImportBookSourceDialog.kt`、`ImportReplaceRuleDialog.kt`、`ImportRssSourceDialog.kt`（`alertCustomGroup` 内嵌块） | 既有分组名建议 + 开关（添加/替换）；回调开关/名称/确定/关闭 | 无 |
| 11 | `dialog_download_choice.xml` | `components/dialog/DownloadChoiceDialog.kt`（`DownloadChoiceState`） | `ui/book/audio/AudioPlayActivity.kt`、`ui/book/changesource/ChangeChapterSourceDialog.kt`、`ui/book/read/BaseReadBookActivity.kt` | 起止章初值；回调起止变更/确定/取消；空值回落规则归宿主 | 无 |
| 12 | `dialog_edit_text.xml` | `components/dialog/EditTextDialog.kt`（`EditTextState`） | 14 处复用点：`lib/dialogs/SourceSharePassphraseDialog`、`book/cache/CacheActivity`、`book/import/local/ImportBookActivity`、`book/manage/BookshelfManageActivity`、`book/read/BaseReadBookActivity`、`book/read/ContentEditDialog`、`book/read/config/BgTextConfigDialog`、`book/read/config/SpeakEngineDialog`、`book/toc/rule/TxtTocRuleActivity`、`book/toc/rule/TxtTocRuleDialog`、`highlight/HighlightGroupManageDialog`、`highlight/HighlightRuleActivity`、`rss/source/manage/GroupManageDialog`、`rss/source/manage/RssSourceActivity` | 初始文本 + 既有值建议；回调文本/确定/关闭；校验落库归各宿主 | `DialogMultipleEditTextLayoutTest.kt:40` 源文读本 XML，迁移时改指 `EditTextDialog` 状态/回调断言，强度不降 |
| 13 | `dialog_font_select.xml` | `ui/font/FontSelectPanel.kt`（`FontSelectState`/`FontItemUi`） | `ui/font/FontSelectDialog.kt`（`CallBack`：curFontPath/默认/选字体） | 扫描字体清单；回调点选路径/默认字体/打开目录/导入/关闭；扫描授权安装落盘归宿主 | 无 XML 源文钉住 |
| 14 | `dialog_highlight_rule_edit.xml` | `ui/highlight/edit/HighlightRuleEditPanel.kt`（`HighlightRuleEditState`） | `ui/highlight/edit/HighlightRuleEditDialog.kt` | 规则实体回显 + 预览样式快照；回调四槽/三勾选/打开样式面板/取消/确定 | `HighlightRuleUiContractTest.kt:51` 源文解析本 XML，迁移改指面板状态断言 |
| 15 | `dialog_highlight_style.xml` | `ui/book/read/HighlightStylePanel.kt`（`HighlightStyleState`/`HighlightChannelUi`） | `ui/book/read/HighlightStyleDialog.kt` | `HighlightStyle` 实体 + `HighlightStyles.presets`；回调预设/通道启停/取色/附加档循环/调校入口/字体字号内边距字距入口/保留字距 | 无 XML 源文钉住 |
| 17 | `dialog_http_tts_edit.xml` | `ui/book/read/config/HttpTtsEditPanel.kt`（`HttpTtsEditState`） | `ui/book/read/config/HttpTtsEditDialog.kt` | `HttpTTS` 实体十槽 + Cookie 勾选；回调槽位/Cookie/查看登录头；实体/SP/库读写归宿主 | `HttpTtsCookieJarTest.kt:34` 源文读本 XML，迁移改指面板断言 |
| 18 | `dialog_login.xml` | `ui/login/SourceLoginPanel.kt`（`SourceLoginState`/`LoginRowUi`/`LoginRowKind`/`LoginMenuAction`） | `ui/login/SourceLoginDialog.kt` + `SourceLoginV2Delegate.kt` | 源 `loginUi` 描述；回调文本/密码/单选/按钮/开关/顶栏动作/关闭；JS 求值/V2 状态机/倒计时归宿主委托 | `LoginUiScriptEvaluatorTest.kt:123` 源文读本 XML，迁移改指面板行模型断言 |
| 22 | `dialog_multiple_edit_text.xml` | `components/dialog/MultipleEditTextPanel.kt`（`MultipleEditTextState`/`MultipleEditFieldUi`） | `ui/book/changesource/ChangeSourceResultOptionsDialog.kt`、`ui/widget/keyboard/KeyboardAssistsConfig.kt` | 两槽初值（后缀/数值形态）；回调逐槽文案/取消/确定；非空区间校验归宿主 | `DialogMultipleEditTextLayoutTest.kt:16` 源文解析本 XML，迁移改指面板字段断言 |
| 23 | `dialog_number_picker.xml` | `components/dialog/NumberPickerPanel.kt`（`NumberPickerState`，原生滚轮走 `AndroidView`） | `ui/widget/number/NumberPickerDialog.kt`（Builder 包装：setTitle/setMax/setMin/setValue/setDisplayedValues/setCustomButton/show） | min/max/初值/展示文案数组；回调滚轮值/中性动作/取消/确定；小数倍率换算归宿主 | 无 XML 源文钉住 |
| 25 | `dialog_photo_view.xml` | `ui/widget/dialog/PhotoViewerPanel.kt`（`onDismiss` + `content` 槽） | `ui/widget/dialog/PhotoDialog.kt` | 图片源（缓存位图/本地书图/网络封面）+ Glide 加载/错误兜底归宿主；宿主经槽注入缩放 PhotoView（AndroidView） | 无 |
| 26 | `dialog_read_aloud.xml` | `ui/book/read/config/ReadAloudPanel.kt`（`ReadAloudState`） | `ui/book/read/config/ReadAloudDialog.kt` | 朗读引擎实例/TTS 调度/SP；回调引擎切换/六传输键/定时/跟随系统/语速/增减/四入口 | `ReadAloudBackToSpeechActionTest.kt:13` 源文读本 XML，迁移改指面板断言 |
| 27 | `dialog_read_bg_text.xml` | `ui/book/read/config/BgTextConfigPanel.kt`（`BgTextConfigState`/`BgImageUi`） | `ui/book/read/config/BgTextConfigDialog.kt` | 阅读样式实体 + 背景图清单；回调样式名/恢复/暗色图标/线型/两开关/粗细间距/三配色/三图标项/导入导出删除/透明度/背景图点选 | `UnderlineConfigTest.kt:187`、`ReviewIconColorSourceTest.kt:57`、`ReviewIconSvgSourceTest.kt:112` 源文读本 XML，迁移改指面板/图标槽断言 |
| 28 | `dialog_read_book_style.xml` | `ui/book/read/config/ReadStylePanel.kt`（`ReadStyleState`/`PageAnim`/`StylePresetUi`） | `ui/book/read/config/ReadStyleDialog.kt` | `ReadBookConfig` 样式字段 + 预设样式列表；回调六工具条入口/四滑杆/翻页动画/分享勾选/预设点选 | `ReadStyleLineSpacingTest.kt:16` 源文解析本 XML，迁移改指面板滑杆断言 |
| 29 | `dialog_read_padding.xml` | `ui/book/read/config/ReadPaddingPanel.kt`（`ReadPaddingState`/`PaddingRegion`） | `ui/book/read/config/PaddingConfigDialog.kt` | 四边边距 + 两组锁定标记；回调区域切换/四边取值/锁定/恢复默认；区域联动归宿主 | `ReadPaddingLayoutTest.kt:94` 源文读本 XML，迁移改指面板断言 |
| 30 | `dialog_reader_info_template.xml` | `ui/book/read/config/ReaderInfoTemplatePanel.kt`（`ReaderInfoTemplateState`） | `ui/book/read/config/TipConfigDialog.kt`（模板子弹窗 `DialogReaderInfoTemplateBinding`） | `ReaderInfoTemplate.placeholders` + 模板实体；回调模板文案/占位符插入/取消/确定 | `TipConfigDialogTemplateWiringTest.kt:15` 源文读本 XML，迁移改指面板断言 |
| 31 | `dialog_recycler_view.xml` | `components/dialog/DialogListShell.kt`（标题/搜索/三态/底部按钮镀铬 + `rows` 槽） | 18 宿主：`lib/prefs/IconListPreference.IconDialog`、`association/ImportBookSourceDialog`、`ImportHighlightRuleDialog`、`ImportLocalBookDialog`、`ImportReplaceRuleDialog`、`ImportRssSourceDialog`、`book/group/GroupManageDialog`、`book/import/remote/ServersDialog`、`book/read/EffectiveReplacesDialog`、`ManualReplaceRulesDialog`、`ReviewDetailDialog`、`read/config/ReaderMenuConfigDialog`、`SpeakEngineDialog`、`TextSelectMenuConfigDialog`、`highlight/HighlightGroupManageDialog`、`rss/article/ReadRecordDialog`、`rss/source/manage/GroupManageDialog`、`widget/keyboard/KeyboardAssistsConfig` | 条目列表由各域适配器喂入；加载/空/错误三态由宿主 VM 流决定；回调搜索变更/条目点选/底部左右按钮 | `ImportBookSourceStateTest.kt:92`、`ReviewDialogResizeSourceTest.kt:18`、`association/SharedFileImportTest.kt:934`（androidTest `R.layout.dialog_recycler_view`）；迁移改指 `DialogListShell` 槽位/三态断言 |
| 32 | `dialog_rule_sub_edit.xml` | `components/dialog/RuleSubEditDialog.kt`（`RuleSubEditState`） | `ui/rss/subscription/RuleSubActivity.kt`（`DialogRuleSubEditBinding` 挂 AlertDialog customView） | 订阅条目回显（类型/名称/Url/自动更新/静默/间隔）；回调类型档/名称/Url/自动更新族/间隔/保存/关闭；Url 非空重复校验归宿主 | 无 XML 源文钉住 |
| 33 | `dialog_select_section_export.xml` | `components/dialog/SelectSectionExportDialog.kt`（`SelectSectionExportState`/`ExportMode`） | `ui/book/cache/CacheActivity.kt`（`configExportSection` 内 AlertDialog） | 当前书籍章节/范围/文件名模板/分册大小；回调档位/文件名/大小/范围/执行文件名脚本/确认/关闭；导出服务归宿主 | 无 XML 源文钉住 |
| 35 | `dialog_sleep_timer.xml` | `components/dialog/SleepTimerDialog.kt`（`SleepTimerState`） | `ui/widget/dialog/SleepTimerDialog.kt` | 当前分钟/章节/是否单集 + 时间/章节预设 + 自定义展开态；回调分钟档/章节档/展开自定义/自定义值/确认自定义/关闭清零/关闭 | `SleepTimerDialogWiringTest.kt:48` 源文解析本 XML（ID/样式/visibility/inputType/maxLength/contentDescription）；Kotlin 源文断言（预设/SP 键/arguments）在宿主重写后仍须保持；XML 结构断言迁移改指面板状态 |
| 36 | `dialog_source_picker.xml` | `components/dialog/SourcePickerDialog.kt`（`SourcePickerState`/`SourcePickerRowUi`） | `ui/book/manage/SourcePickerDialog.kt` | 启用书源流 + 搜索关键字；回调搜索/点选/打开延迟步进盘/关闭；空/离线兜底归宿主 | 无 |
| 37 | `dialog_text_view.xml` | `components/dialog/TextContainerDialog.kt`（`TextContainerState`/`TextContainerSectionUi`/`TextContainerMode`） | `ui/widget/dialog/TextDialog.kt` | 正文 + 渲染模式 + 分节清单 + 搜索命中；回调搜索/上一条/下一条/分节选择/全屏编辑/关闭；Markwon/Glide 插件链归宿主注入 | `DialogViewLifecycleContractTest.kt:202` 源文读本 XML，迁移改指面板断言 |
| 39 | `dialog_toc_regex.xml` | `components/dialog/TocRulePickerDialog.kt`（`TocRulePickerState`/`TocRuleRowUi`） | `ui/book/toc/rule/TxtTocRuleDialog.kt` | 目录规则清单（DAO observeAll）+ 搜索过滤；回调搜索/单选/启用开关/编辑/删除/新增/导入/确定/关闭 | 无 XML 源文钉住 |
| 40 | `dialog_toc_regex_edit.xml` | `components/dialog/TocRuleEditDialog.kt`（`TocRuleEditState`） | `ui/book/toc/rule/TxtTocRuleEditDialog.kt` | 规则回显（名称/正则/替换/示例）；回调四槽/保存/复制/粘贴/关闭；名称非空 + 正则可编译校验归宿主 | 无 |
| 41 | `dialog_web_view.xml` | `components/dialog/WebViewContainer.kt`（标题/关闭壳 + `webSlot` 槽） | `ui/widget/dialog/BottomWebViewDialog.kt`（`BottomSheetDialogFragment`，平台 WebView/WebViewPool） | url/html；WebView 实例由宿主经槽位 `AndroidView` 注入；JS 桥/文件选择/销毁生命周期归宿主；帧内槽位离线占位 | 无 XML 源文钉住 |
| 42 | `dialog_webdav_server.xml` | `components/dialog/ServerConfigDialog.kt`（`ServerConfigState`） | `ui/book/import/remote/ServerConfigDialog.kt` | 服务器条目回显（名称/类型/Url/用户名/密码/可见性）；回调名称/类型/地址/用户名/密码/明文切换/保存/关闭；校验同步归宿主 | 无 |

### C 类 · 无对应组件，需新建（2 件）

| # | XML | 宿主 | 旧链路口径 / 状态来源 | 待建组件口径 | 钉住测试 |
| --- | --- | --- | --- | --- | --- |
| 34 | `dialog_simulated_reading.xml` | `ui/book/read/BaseReadBookActivity.kt#showSimulatedReading()`（`DialogSimulatedReadingBinding` 挂 AlertDialog customView） | Book 模拟阅读字段：启用开关 `getReadSimulating()`、起始章 `getStartChapter()`、每日章数 `getDailyChapters()`、起始日期 `getStartDate()`；确定落 `setStartDate/setDailyChapters/setStartChapter/setReadSimulating` + `savePreservingCustomCoverUrl` + 清章节重刷；日期选择走平台 `DatePickerDialog` | 新建 `SimulatedReadingDialog(state: SimulatedReadingState(enabled, startChapter, dailyChapters, startDateLabel), onEnabledChange, onStartChange, onNumChange, onPickDate, onConfirm, onDismiss)`；日期盘由宿主回调拉起，组件不持 Context/JS/库 | 无 XML 源文钉住 |
| 38 | `dialog_tip_config.xml` | `ui/book/read/config/TipConfigDialog.kt`（`DialogTipConfigBinding`，含 `ReaderInfoTemplateBinding` 子弹窗） | 标题族：标题模式四档/标题字号/行距/字体/字重/颜色/分章标题开关/标题数字样式/大小/间距/颜色/距顶距底；页眉页脚模式/模板六槽/提示字号/提示色/分隔色；事件总线 `UP_CONFIG` 刷样式；字体选择接 `FontSelectDialog.CallBack`；取色走平台 `ColorPickerDialog` | 新建阅读标题/页眉页脚配置面板（状态分块：标题模式/字号/行距/字体/字重/颜色/数字族/页眉页脚模式/六模板槽/提示字号/提示色/分隔色），回调上抛；取色/字体/模板子弹窗由宿主编排；占位符插入复用 `ReaderInfoTemplatePanel` | 5 条测试源文钉住：`TipConfigDialogTemplateWiringTest.kt:57`、`TipTextSizeTest.kt:64`、`TitleFontTest.kt:46`、`TitleLineSpacingTest.kt:54`、`TitleNumberSpacingTest.kt:37`；迁移改指新面板状态/滑杆断言，强度不降 |

**D1–D3 漏建原因（复盘）**：D1/D2/D3 优先造「VM/实体输入清晰、回调可纯 lambda 化」的弹窗；这两件是阅读器设置族重表单——`tip_config` 跨标题模式/字体/字重/颜色/页眉页脚/模板多组状态，且耦合 `UP_CONFIG` 总线、`FontSelectDialog.CallBack` 与平台取色盘；`simulated_reading` 耦合 Activity 内 Book 字段读写、章节重刷与平台日期盘。二者输入出口多、平台控件编排重，D3 文档按「阅读器设置族」整体延后，未单列组件；本批登记为 C 类待建，不臆造半成品面板。

### 残留特例（1 件）

| # | XML | 现状 | 钉住测试 | 处置口径 |
| --- | --- | --- | --- | --- |
| 16 | `dialog_highlight_underline.xml` | 主链宿主 `ui/book/read/UnderlineEditDialog.kt` 已是 Compose（Dialog 壳 + 内部承载，width∈[0,10]、distance∈[0,30]，提交前 `Underline.normalized()` 归一化）；旧 XML 主代码零 inflate | `app/src/test/java/io/legado/app/ui/book/read/HighlightStyleDialogTest.kt:80` 源文读 `dsb_width`/`dsb_distance`/`max=20`/`max=60` | 测试断言指针改指 `UnderlineEditDialog` 内部状态（width/distance 区间与归一化），删旧 XML；不删断言、不 @Ignore |

## 三、四扫方法与全量结论

- **扫 1 · R.layout / Binding 代码引用**：`git grep "R.layout.dialog_"` 与按 `Dialog*Binding` 类名补扫 `main` 全 `*.kt`；
  A 类 4 件旧 Binding 仅各自宿主引用，宿主重写后零残留。
- **扫 2 · XML `<include>` 互引**：`git grep "include layout" main -- '*.xml'`；弹窗族零互引（仅 `dialog_toc_regex.xml`
  内嵌公共 `view_search`，非弹窗布局）。
- **扫 3 · Manifest 引用**：`git grep "dialog_" main -- app/src/main/AndroidManifest.xml`；零命中（弹窗非 Activity，不登记 Manifest）。
- **扫 4 · 测试源文引用**：`app/src/test`、`app/src/androidTest`、`screenshot/src/test` 三源集按 XML 路径串与
  `R.layout.` 双扫；钉住清单见第二节各件末列与第四节。
- **删件前置**：任一 XML 删前必须复扫四扫全零（测试钉住件须先完成断言迁移）；B/C 类宿主未接前 XML 保留，
  严禁先删旧链造成空白态或编译红。

## 四、钉住测试迁移口径（强度不降）

- 迁移原则：旧断言读 XML 视图 ID / 样式 / SeekBar max / visibility / inputType / maxLength / contentDescription，
  迁移后改读对应 Compose 组件的状态数据类字段、回调形参与面板暴露的区间/文案；断言覆盖维度（档位、区间、初值、
  回调归宿）一条不删，阈值不放宽。
- 两类断言分流：
  1. **Kotlin 源文断言**（预设常量、SP 键名、arguments 键、回调调用）：宿主重写后只要保留同名常量/键/回调即继续成立，
     不随 XML 删除而失效；宿主改写时不得删减这些契约符号。
  2. **XML 结构断言**（解析布局树取 ID/属性）：XML 删除后必须改指组件源码/状态类断言；未完成迁移前该 XML 不得删。
- 禁止：删断言、`@Ignore`、`continue-on-error`、以空断言占位；测试夹具离线样例文案，不起 VM/Room/网络/路由。

## 五、二阶影响推演

- **宿主桥接统一口径**：Fragment 宿主走 `DialogFragment()` + `onCreateView` 返回 `ComposeView`，
  状态用 `mutableStateOf`/`remember` 装配，回调 lambda 直转 VM/实体方法；`Dialog` 子类宿主
  （`PageKeyDialog`）保留壳，`setContentView(ComposeView…)`。BaseDialogFragment 的 e-ink 去 dim / 软键盘适配，
  在 Compose 宿主 `onStart` 按需复刻；`observeLiveBus` 事件订阅由宿主既有 override 保留。
- **列表族（recycler_view 18 宿主）**：旧 `FastScrollRecyclerView` + 适配器行不再复活；条目经 `DialogListShell.rows`
  槽注入 `LazyColumn`。旧壳拖拽手柄（排序）新壳不承载，排序回写归宿主手势层；空/加载/错误三态由组件兜底，宿主喂流。
- **平台控件边界**：原生滚轮（NumberPicker）、缩放 PhotoView、平台 WebView 经 `AndroidView` 槽承载，
  工厂在组合期内部取 Context，Context 不提升为组件形参；WebView 池化/文件选择/JS 桥生命周期归宿主编排层。
- **组件形参清洁度**：沿用 D1/D2/D3 红线——组件公开形参只含状态数据类 + 回调 lambda，
  不注入 Context/Activity/Fragment/ViewModel/Application/SP/DAO/Bitmap/Uri/Intent；封面/图片以 URL 字符串槽表达。
- **帧负载**：本批 A 类 4 面板已在既有 `DialogRewriteSnapshotPartB` 出帧；C 类新建组件随批次补帧到
  `DialogRetireSnapshotPartA.kt`，帧内只灌纯展示模型与空回调，不碰 Room/网络/磁盘/系统分享。
- **风险兜底**：空数据/离线/加载中三态在列表族组件显式兜底；表单字段缺省由宿主状态灌入；
  颜色/曲线/时长一律取 `ComponentPalette`/`ComponentTokens`，面板内零硬编码 hex。

## 六、未决与后续批次建议

1. **B 类 35 件分批**：建议先接「实体快照 + onChange 副本回写」型薄宿主（字体/高亮规则/HTTP TTS/朗读/样式/边距/
   背景文字/源码选择/目录规则族），再接列表族 18 宿主（适配器行 → `rows` 槽迁移量最大，单列一批）。
2. **C 类 2 件**：`simulated_reading` 表单型可先建；`tip_config` 标题/页眉页脚族字段最多，且挂 5 条钉住测试，
   建议独立一批，先迁测试断言再切宿主删 XML。
3. **残留 1 件**：`highlight_underline` 随 `HighlightStyleDialogTest` 断言迁移后清退。
4. 每批交付前：四扫复扫 → 钉住测试断言迁移 → 宿主切 Compose → 删 XML；CI 绿后再并下一批，不在未验编译前留双轨。

## 七、纪律自证

- 未本地编译：未执行 `gradlew`/`gradle`/`javac`/`kotlinc`；编译与出帧只走云端 CI。
- 未 `checkout`/`worktree`/`merge`/`reset`/`rm`；`rm -f` 仅限派单口径临时索引文件
  （`docs/研究/接线/工作区/idx-DXR`）。
- 未动 `refs/heads/main`、未 push 远端；交付只写 `refs/heads/integ/DXR`，单父提交 `-p 9309f0e5`。
- 未改排版引擎（文本解析/分章/分页/文字渲染/翻页逻辑）；未改 `verify.yml`/`build.gradle`/`libs.versions.toml`。
- 未加 `@Ignore`、未删存活断言、未禁测试；未留旧 XML + 新组件双轨兼容层。
- 索引组装口径：`GIT_INDEX_FILE=docs/研究/接线/工作区/idx-DXR` → `rm -f` 索引 → `git read-tree 9309f0e5` →
  差异面 `git diff --name-only $(git merge-base 9309f0e5 <theirs>) <theirs>` → 每件 `B=$(git rev-parse '<theirs>:<path>')`
  → `git update-index --add --cacheinfo 100644,$B,<path>`（删除 `--force-remove`）→ `git write-tree` →
  `git commit-tree $T -p 9309f0e5 -m "..."`（只给一个父）→ `git update-ref refs/heads/integ/DXR $C`。
- 复扫命令：`git -c core.quotePath=false diff --name-only 9309f0e5 refs/heads/integ/DXR`。
