# 接线 WD：Compose 弹窗接真实宿主，替换旧 ViewBinding 链

## 0. 锚点与口径

- 开工 `git rev-parse main` 实测锚定：`757e3b3766f6b9e5e629d082a4a2f0f5976c97fa`（`origin/main` 同值）。派单提示中的 `d26b2a3f21c631836c1e7f25ceb9309818dca951` 实为 `integ/D2` 尖提交，非 main 基准；本批组装父提交只取真实 main。
- 交付引用：`refs/heads/integ/WD`；单树并入，父提交仅一个（main = `757e3b376`）。
- 本批范围：D1/D2/D3 已落 Compose 组件的宿主接线。已接 **11** 个宿主；其余见第三节未接清单与卡点。
- 组件均在 `app/src/main/java/io/legado/app/ui/components/dialog/`（D2 面板在 `ui/book/read/`、`ui/highlight/edit/`、`ui/book/manga/` 等域）。

## 一、宿主分组表（已接 11）

按宿主类型分两组：平台 `android.app.Dialog` 宿主 2 个；`DialogFragment` 宿主 9 个。
同一宿主只改一次，状态在宿主侧读好传入组件，回调 lambda 原样转发旧业务逻辑。

### A. 平台 Dialog 宿主（`Dialog(context)`，静态 `.show()` 入口不变）

| # | 旧宿主 | 旧 XML / Binding | 新组件 | 状态桥 | 回调保持 |
| --- | --- | --- | --- | --- | --- |
| 1 | `ui/widget/dialog/WaitDialog.kt` | `dialog_wait.xml` / `DialogWaitBinding` | `components.dialog.WaitOverlay` | 提示文案提升为 Compose 状态字段，默认 `@string/loading`；`setText(String)` / `setText(Int)` 两重载签名不变 | 无交互；`setCanceledOnTouchOutside(false)` 保留；程序化 dismiss 不变 |
| 2 | `ui/widget/dialog/UrlOptionDialog.kt` | `dialog_url_option_edit.xml` / `DialogUrlOptionEditBinding` | `components.dialog.UrlOptionDialog` | 十字段 + useWebView 整表状态初始为空（旧链路同样不回填）；`UrlOptionState` 整表副本上抛 | 确定：拼装 `AnalyzeUrl.UrlOption` → `GSON.toJson` → `success(json)` → dismiss，顺序不变；取消关闭 |

### B. DialogFragment 宿主（构造 / arguments / Callback 接口签名不变）

| # | 旧宿主 | 旧 XML / Binding | 新组件 | 状态桥 | 回调保持 |
| --- | --- | --- | --- | --- | --- |
| 3 | `ui/book/bookmark/BookmarkDialog.kt` | `dialog_bookmark.xml` / `DialogBookmarkBinding` | `components.dialog.BookmarkDialog` | 章节名 / 摘录 / 备注初始自入参 `Bookmark`；`isEditing = editPos >= 0` | 保存回写 `bookmark.bookText/content` → IO 协程 `bookmarkDao.insert` → dismiss；删除 `delete` → dismiss；取消关闭；DAO 线程不变 |
| 4 | `ui/book/audio/config/AudioSkipCredits.kt` | `dialog_audio_skip_credits.xml` / `DialogAudioSkipCreditsBinding` | `components.dialog.AudioSkipCreditsDialog` | 作用域 / 片头 / 片尾秒数读 `Book` + `AppConfig`；标签取 5 条字符串资源 | 作用域切换回写 `setAudioSkipUsingGlobal` 并重读秒数；片头/片尾按作用域落 `AppConfig` 或 `Book`；关闭仍 `book.savePreservingCustomCoverUrl()` |
| 5 | `ui/rss/favorites/RssFavoritesDialog.kt` | `dialog_rss_favorite_config.xml` / `DialogRssFavoriteConfigBinding` | `components.dialog.RssFavoriteDialog` | 标题 / 分组初始自 arguments；留空回写原值（含 null），与旧链路一致 | 保存 `Callback.updateFavorite(title, group)`；删除 `Callback.deleteFavorite()`；回调取 parentFragment 兜底 activity；关闭时机不变 |
| 6 | `ui/video/config/SettingsDialog.kt` | `dialog_video_settings.xml` / `DialogVideoSettingsBinding` | `components.dialog.VideoSettingsDialog` | 四个勾选 + 倍速标签读 `VideoPlay` 静态配置；开局全屏行随自动播放显隐（同旧 `ctStartFull`） | 勾选直写 `VideoPlay`；倍速仍拉起旧 `NumberPickerDialog`（5..60，默认 30），自定义默认 / 选定两分支不变；`CallBack` 接口保留（空体） |
| 7 | `ui/code/config/ChangeThemeDialog.kt` | `dialog_edit_change_theme.xml` / `DialogEditChangeThemeBinding` | `components.dialog.EditChangeThemeDialog` | 跟随系统开关 + 明暗判断 + 主题序号读 `AppConfig` / `ThemeConfig`；左右列标签取 8 条主题串 | 选档按明暗落 `editTheme` / `editThemeDark` 偏好；`CallBack.upTheme(index)` 回调不变；`onAttach` 取回调宿主不变 |
| 8 | `ui/widget/dialog/VariableDialog.kt` | `dialog_variable.xml` / `DialogVariableBinding` | `components.dialog.VariableDialog` | 标题 / 键 / 变量值 / 注释读 arguments；变量值可编辑，键与注释只读 | 保存 `Callback.setVariable(key, variable?)` → `dismissAllowingStateLoss`；回调取 parentFragment 兜底 activity |
| 9 | `ui/code/config/SettingsDialog.kt` | `dialog_edit_settings.xml` / `DialogEditSettingsBinding` | `components.dialog.EditSettingsDialog` | 字号串 / 自动补全 / 六位不可视字符掩码读 `AppConfig`；掩码快照提升到 Fragment 字段 | 字号拉起旧 `NumberPickerDialog`（9..36，默认 16）；补全即时落偏好并回 `upEdit`；六位掩码仍在 `onDismiss` 一次性拼装落库，与旧关闭时机一致；`CallBack.upEdit` 签名不变 |
| 10 | `ui/book/read/config/ClickActionConfigDialog.kt` | `dialog_click_action_config.xml` / `DialogClickActionConfigBinding` | `components.dialog.ClickActionConfigDialog` | 九宫格区域 → `clickAction*` 偏好映射表；格文案读 15 项动作串 | 点格仍拉起旧 `selector` 动作选择器，选定回写对应偏好；`bottomDialog++/--` 计数、销毁时 `AppConfig.detectClickArea()` 时机不变 |
| 11 | `ui/code/CurlAnalyzeUrlDialog.kt` | `dialog_curl_analyze_url.xml` / `DialogCurlAnalyzeUrlBinding` | `components.dialog.CurlAnalyzeUrlDialog` | 方向 / 输入 / 输出提升为 Compose 状态字段；初始方向按 `looksLikeCurl` 判定；提示语随方向切换 | 转换走旧 `CurlAnalyzeUrlConverter` 两分支 + 异常文案映射；复制 `sendToClip`；插入走 `Callback.onCurlAnalyzeUrlInsert` 回包，成功关闭 / 失败 toast 顺序不变 |

## 二、已删 XML 清单（9 件，主代码零残留 binding 引用）

下列 XML 对应宿主已全部切到 Compose 链，且 main 树无第二处 inflate / 测试钉住，本批从树中删除：

1. `app/src/main/res/layout/dialog_wait.xml`
2. `app/src/main/res/layout/dialog_bookmark.xml`
3. `app/src/main/res/layout/dialog_audio_skip_credits.xml`
4. `app/src/main/res/layout/dialog_rss_favorite_config.xml`
5. `app/src/main/res/layout/dialog_video_settings.xml`
6. `app/src/main/res/layout/dialog_edit_change_theme.xml`
7. `app/src/main/res/layout/dialog_url_option_edit.xml`
8. `app/src/main/res/layout/dialog_edit_settings.xml`
9. `app/src/main/res/layout/dialog_curl_analyze_url.xml`

### 暂留未删 XML（2 件，源文测试钉住，非残留活链）

- `dialog_variable.xml`：`app/src/test/java/io/legado/app/ui/widget/dialog/VariableDialogLayoutTest.kt` 逐 id / 内边距断言旧 XML；宿主已切 Compose，XML 待测试断言改 Compose 后清退。
- `dialog_click_action_config.xml`：`app/src/test/java/io/legado/app/ui/book/read/config/ClickActionConfigDialogInsetTest.kt` 钉住 `root_view` 与内边距；同上暂留。

## 三、未接清单与卡点（按族分组，不许含糊）

### D1 规则族（`components/dialog/`）

| 组件 | 宿主 | 卡点 |
| --- | --- | --- |
| `ChangeBookSourceDialog` | `ui/book/changesource/ChangeBookSourceDialog.kt`（576 行） | 宿主 RecyclerView 适配器 + 书源 DAO 流 + 评分 / 耗时 / 当前源着色逻辑未移植；组件行模型 `SourceRowUi` 已就绪，但流收集与行渲染宿主层未接；本批不动适配器链。 |
| `ChangeChapterSourceDialog` | `ui/book/changesource/ChangeChapterSourceDialog.kt`（884 行） | 除源列表流外，还含目录面板勾选、批量三键（跳过 / 缓存下一章 / 完成）、下载区间复用；状态机跨三块，需整段重排。 |
| `ChangeCoverDialog` | `ui/book/changecover/ChangeCoverDialog.kt` | 封面缩略图经 Glide 加载位图；组件只收 URL / 文案槽位，无位图渲染槽位。按纪律不在宿主补假图，待组件补图片槽位后再接。 |
| `CodeViewDialog` | `ui/widget/dialog/CodeDialog.kt`（493 行） | 旧宿主菜单动作以 id 上抛、代码编辑态、纵向位置滑杆、替换预览勾选交织；组件菜单模型就绪，但编辑器交互与位置回写宿主层未接。 |
| `ContentEditDialog` | `ui/book/read/ContentEditDialog.kt`（679 行） | 搜索栏（关键词 / 正则 / 忽略大小写 / 命中计数 / 上一条下一条）状态机 + 位置滑杆 + 加载态；组件回调齐全，宿主搜索状态未接。 |
| `CustomGroupDialog` | `ui/association/ImportBookSourceDialog.kt`、`ImportReplaceRuleDialog.kt`、`ImportRssSourceDialog.kt` | 旧链是三处内嵌 `alertCustomGroup` 块，非独立 Dialog；组件为独立面板，需三处 AlertDialog 改造后才能挂。 |
| `DownloadChoiceDialog` | `ui/book/read/BaseReadBookActivity.kt`、`ui/book/audio/AudioPlayActivity.kt`、`ui/book/changesource/ChangeChapterSourceDialog.kt` | 三处复用，起止章空值回落 / 区间校验规则分散在各宿主；需逐处对齐后再接。 |
| `EditTextDialog` | 14 处复用点（`lib/dialogs/SourceSharePassphraseDialog.kt`、`CacheActivity`、`ImportBookActivity`、`BookshelfManageActivity`、`BaseReadBookActivity`、`ContentEditDialog`、`BgTextConfigDialog`、`SpeakEngineDialog`、`TxtTocRuleActivity`、`TxtTocRuleDialog`、`HighlightGroupManageDialog`、`HighlightRuleActivity`、`GroupManageDialog`、`RssSourceActivity`） | 各处初始值 / 建议列表 / 校验 / 落库逻辑不同，需逐处接线；本批未动。 |

### D2 面板族

| 组件 / 面板 | 宿主 | 卡点 |
| --- | --- | --- |
| `HighlightStylePanel` | `ui/book/read/HighlightStyleDialog.kt` | 通道列启停 / 颜色 / 附加档 / 调校入口 + 字体字号行，宿主 `HighlightStyle` 实体映射面大。 |
| `ReadStylePanel` | `ui/book/read/config/ReadStyleDialog.kt` | 四条滑杆 + 翻页动画五选 + 预设样式条 + 分享勾选，`ReadBookConfig` 样式字段映射未接。 |
| `ReadPaddingPanel` | `ui/book/read/config/PaddingConfigDialog.kt` | 三段区域联动 + 左右 / 上下锁定 + 恢复默认，区域联动逻辑归宿主。 |
| `BgTextConfigPanel` | `ui/book/read/config/BgTextConfigDialog.kt` | 颜色选择器 / 图标模板弹窗 / 导入导出删除 / 背景图条，跨弹窗嵌套。 |
| `HighlightRuleEditPanel` | `ui/highlight/edit/HighlightRuleEditDialog.kt` | 四槽 + 三勾选 + Style 动作与预览行，校验落库未接。 |
| `HttpTtsEditPanel` | `ui/book/read/config/HttpTtsEditDialog.kt` | 十槽 + Cookie 勾选 + 查看登录头，`HttpTTS` 实体读写未接。 |
| `FontSelectPanel` | `ui/font/FontSelectDialog.kt` | 文件扫描 / 目录授权 / 字体安装 / SP 读写归宿主。 |
| `SourceLoginPanel` | `ui/login/SourceLoginDialog.kt` + `SourceLoginV2Delegate.kt` | V2 委托动态行树（倒计时 / 错误挂回 / 状态命令）由 JS 求值逐轮驱动，未映射进静态快照；按 D2 边界说明，V2 专用行仍走委托件旧视图链，未在面板内伪造第二套状态机。 |
| `MultipleEditTextPanel` | `ui/book/changesource/ChangeSourceResultOptionsDialog.kt`、`ui/widget/keyboard/KeyboardAssistsConfig.kt` | 两宿主一 / 双槽表单 + 数值区间校验，未接。 |
| `NumberPickerPanel` | `ui/widget/number/NumberPickerDialog.kt` | 组件经 `AndroidView` 承载原生滚轮；宿主包装（小数倍率 / 枚举标签换算）待接。 |
| `PhotoViewerPanel` | `ui/widget/dialog/PhotoDialog.kt` | 缩放 PhotoView 与 Glide 错误兜底归宿主，内容槽待注入。 |
| `MangaColorFilterPanel` | `ui/book/manga/config/MangaColorFilterDialog.kt` | 五条滑杆 + 渲染刷新 / 落库未接。 |
| `MangaEpaperPanel` | `ui/book/manga/config/MangaEpaperDialog.kt` | 阈值滑杆 + 落库未接。 |
| `MangaFooterSettingPanel` | `ui/book/manga/config/MangaFooterSettingDialog.kt` | 六勾选 + 两组单选 + 事件总线刷新未接。 |
| `ReadAloudPanel` | `ui/book/read/config/ReadAloudDialog.kt` | 引擎行 / 传输键 / 定时 / 语速 / 跟随系统 + TTS 调度未接。 |
| `ReaderInfoTemplatePanel` | `ui/book/read/config/TipConfigDialog.kt` | 模板编辑 + 占位符芯片插入，实体落库未接。 |
| `PageKeyPanel` | `ui/book/read/config/PageKeyDialog.kt` | 旧宿主靠 `EditText` 焦点 + `onKeyDown` 拦截硬件键追加逗号；组件无焦点 / 按键槽位，不伪造。 |
| （已 Compose） | `ui/book/read/UnderlineEditDialog.kt` | 主链已是 Compose；旧 `dialog_highlight_underline.xml` 由 `HighlightStyleDialogTest.kt` 源文断言钉住，随测试更新后清退。 |

### D3 容器 / 规则族

| 组件 | 宿主 | 卡点 |
| --- | --- | --- |
| `RuleSubEditDialog` | `ui/rss/subscription/RuleSubActivity.kt`（`DialogRuleSubEditBinding` 挂 AlertDialog customView） | AlertDialog 建造块改造 + 类型 chips / 联动禁用未接。 |
| `SelectSectionExportDialog` | `ui/book/cache/CacheActivity.kt`（`configExportSection` 内 AlertDialog） | 档位联动 + 文件名脚本执行 + 范围校验归导出服务，未接。 |
| `SleepTimerDialog` | `ui/widget/dialog/SleepTimerDialog.kt` | 时间 / 章节双档 + 自定义输入展开 + `useEpisodes` 文案切换，未接。 |
| `SourcePickerDialog` | `ui/book/manage/SourcePickerDialog.kt` | 启用书源 DAO 流 + 搜索过滤 + 延迟步进盘入口，未接。 |
| `TextContainerDialog` | `ui/widget/dialog/TextDialog.kt`（418 行） | Markwon / Glide 图片插件链、目录抽屉、定时关闭角标；富渲染插件链归宿主注入。 |
| `TocRulePickerDialog` | `ui/book/toc/rule/TxtTocRuleDialog.kt` | 规则 DAO 流 + 启用开关 + 编辑 / 删除 + 新增 / 导入菜单分流，未接。 |
| `TocRuleEditDialog` | `ui/book/toc/rule/TxtTocRuleEditDialog.kt` | 四字段 + 复制 / 粘贴剪贴板回填 + 正则校验，未接。 |
| `ServerConfigDialog` | `ui/book/import/remote/ServerConfigDialog.kt` | VM 异步 init 回灌 + flexbox 三行动态行 + 密码明密文切换，未接。 |
| `WebViewContainer` | `ui/widget/dialog/BottomWebViewDialog.kt`（1402 行） | `PooledWebView` 回收池 / JS 桥 / 文件选择 / 生命周期销毁归宿主编排层；槽位待挂 AndroidView。 |
| `DialogListShell` | 各域列表型弹窗逐个宿主 | 通用壳；条目槽由各域适配器 / 流注入，需逐宿主接。 |

## 四、行为差异清单（含顺手改动说明）

1. **标签本地化缺口（视觉，非行为）**：`BookmarkDialog` 组件标题 / 输入框 hint 为英文占位且无标签槽位，宿主无法注入中文串；本批未在宿主补假文案。其余组件标题 / 标签槽位已由宿主取字符串资源灌入。
2. **UrlOption method / charset 下拉建议值**：旧链 `FilterValues("POST","GET")` 与 `AppConst.charsets` 下拉建议，组件为纯文本输入框，无下拉槽位；保留纯文本输入，未伪造下拉。
3. **Curl 菜单处理中禁用态**：旧插入回调 pending 期间禁用插入项；组件无 pending 禁用槽位，未补假禁用按钮。
4. **`ChangeThemeDialog` 重入守卫去除**：旧 ChipGroup 监听器内 `isClick` 防程序清空触发回调；Compose `DialogRadioOption` 单次点按触发一次回调，不存在程序联动回调，守卫无对应物，去除不改变用户可见行为。
5. **`VariableDialog` 嵌套 VM 去除**：旧嵌套 `ViewModel.execute` 仅把 Bundle 字符串搬到 IO 线程再回灌视图；Bundle 在显示前已挂载，新链路直读 arguments，展示值一致，未保留该空转 VM。
6. **`adaptationSoftKeyboard` 标志未复刻**：旧 `BaseDialogFragment(layout, true)` 附带点背景关闭 / 透明底行为；Compose 宿主未复刻该背景点击关闭（见二阶影响）。
7. **未接线的滑杆松手语义**：`AutoReadDialog` 旧链松手才落 `autoReadSpeed` 并刷新 TTS 语速；组件只给连续 `onValueChange`，无 release 回调。该弹窗本批未接，未强行改成连续落库。

## 五、二阶影响推演

1. **ComposeView 在 DialogFragment 内的生命周期**：组合生命周期随 Fragment 视图；dismiss 时视图 detach，默认策略 `DisposeOnDetachedFromWindow` 释放组合。本批 Fragment 宿主均保留原有 `onStart` 布局 / 窗口flags 与 `onDismiss` 回调（保存实体、计数递减、掩码落库等），dismiss 时机与旧链一致。
2. **平台 Dialog 宿主的生命周期**：`WaitDialog` / `UrlOptionDialog` 是裸 `android.app.Dialog`，ComposeView 的 LifecycleOwner 取自 Activity context；无 Fragment 状态保存。配置重建（旋转）下表单状态不保证保留，与旧平台 Dialog 行为一致；该项待云端 CI 与真机复核。
3. **键盘行为**：旧 `adaptationSoftKeyboard` 分支会把窗口背景置透明并给根视图挂点击关闭；新 Compose 面板未复刻该点击关闭。表单类弹窗（UrlOption / Variable / Bookmark 等）键盘弹出 / 收起与 WindowInsets 适配需 CI 出帧后复核。
4. **ViewBinding 生成类**：已删 XML 对应的 Binding 类不再生成；主代码 kt 已移除全部 `databinding.*` import 与 `viewBinding` 委托。暂留的 2 件 XML 其 Binding 类仍会生成，但主代码已不引用。
5. **对其他模块**：本批只改宿主 kt 与其旧 XML；未改 VM / DAO / 实体 / 路由；回调接口（`Callback` / `CallBack`）签名逐字保留，调用方零改动。
6. **潜在风险与兜底**：状态全部由宿主读侧装配、写侧回调上抛，组件不接 SP / DAO / Context；空输入 / 空列表走组件既有兜底；Compose 状态字段提升到 Fragment 或 Dialog 层级，保证组合域外方法（转换 / 落库 / 插入回包）读写一致。

## 六、纪律自证

- 未本地编译：未调用 `gradlew` / `gradle` / `javac` / `kotlinc`；编译验证只走云端 CI。
- 未执行 `checkout` / `worktree` / `merge` / `reset`；`rm -f` 仅用于清本批临时索引 `idx-WD`。
- 未动 `refs/heads/main`，未 push 远端；交付只写 `refs/heads/integ/WD`，单父提交。
- 未碰 list / activity / screen 批次文件；未改 verify.yml / build.gradle / 既有快照帧。
- 宿主状态 / 回调对照 main 树源码逐件对齐；组件形参仅状态 + 回调，未把 ViewModel / SP / DAO / Context / 位图传进组件。
- 缺口均在第三、四节如实入账，未以面板交付冒充链路接通；未为编译通过删除功能分支。
