# 接线-ST：B3 设置页状态上提解耦 + 规格对照 + 三帧快照

## 〇、锚点与范围

- 开工锚定：`git rev-parse main` 实测起点 = `b6779d32f23ccba4c5c9837c197618f411670abd`（接线 VC 提交）。组装前复核 main 已前移至 `3352072f3be7feeb561d12f5eefaa49e600edf8e`（`b6779d32f` 为其祖先；中间两提交 `7ff5b8a57` / `3352072f3` 经 `git diff --name-only` 复核未触碰本批任何文件）。
- 交付引用：`refs/heads/integ/ST`；本批无既有 theirs 引用，单父提交 `commit-tree -p <main>`，父指针挂组装时 main HEAD `3352072f3`。
- 收口对象：`app/src/main/java/io/legado/app/ui/config/b3/` 五件主源 + 我的页宿主 `MyProfileScreen.kt`；新增纯状态 / 动作契约 / 宿主桥 + 三帧快照。
- 问题原貌：`B3SettingScreen` 直挂 `LocalContext` / SharedPreferences 桥 / 动作协程句柄，Groups 内联读偏好、写落盘、拉起 Activity，Paparazzi 离线起不来，设置页一直没有视觉证据（`MainShellSnapshotTest` 旧注释已留痕）。
- 本批不改任何设置项的实际行为：读取键位、缺省回落、钳制区间、落盘路径、动作次序、观测桥持有方式、三族面板挂接全部沿用旧 Groups / Screen 既有口径，只做状态搬运与动作收口。
- 基线纠偏：开工时工作区旧于 main HEAD，本批所有拆分以 main HEAD blob 为准；Models / Actions / PrefBridge / Targets 四件未改动，原样沿用 main 树。

## 一、解耦说明（哪些值从哪来、怎么上提）

### 1.1 解耦前的直挂点（旧 main HEAD `B3SettingScreen.kt` / `B3SettingGroups.kt`）

- 外观：`rememberB3String(PreferKey.themeMode, "0")`、`rememberB3Int(PreferKey.fontScale, 0)`。
- 阅读：`rememberB3String(PreferKey.fontFolder, …)`、`rememberB3Int(SfxModePrefStore.PREF_KEY, …)`、`rememberB3Int(SfxPlaybackEntry.PREF_VOLUME_KEY, …)`、`rememberSfxRingerMode()` 系统铃声桥、`SfxPlaybackWiring.isWired()` / `.diagnostics()` 静态状态、`ShareCardSettings.inscription()` 偏好门面。
- 备份与云同步：`rememberB3String(webDavUrl / webDavAccount / webDavPassword, …)`。
- 开关行：`B3RowCard` 内 `rememberB3Boolean(row.key, row.def)`，翻转时 `context.putPrefBoolean(...)` 直写偏好。
- 侧效：`rememberB3SettingActions()` 持有 Context / 协程作用域；外链、清缓存、清 WebView、VACUUM、备份、WebDAV 测试 / 配置刷新、三态循环 / 选档 / 音量、题字落盘、星图 / 战役 Activity 拉起全部在组合内发起。
- Room：渲染链路不直读 DAO；`appDb` 仅出现在 `shrinkDatabase` 侧效动作内（VACUUM），随动作契约上提宿主。数据管理组（`b3DataManageGroup`）内部自读 Context / Room / IO 桥，属数据管理批次自身解耦边界，本批不动。

### 1.2 解耦后分层

- 纯屏幕 `B3SettingScreen(state, onAction, modifier, reduceMotion, renderDomainGroups)`：只消费 `B3SettingUiState`，向下发 `B3SettingAction`；不出现 `LocalContext` / SP / Room / 协程作用域句柄。弹层槽位（文本 / 数字盘 / 单选 / 确认）、三族面板槽位、器谱覆盖层属屏幕本地 UI 态，保留在屏内；目标确认回调内只发动作，不直写偏好。
- 宿主桥 `B3SettingHost(modifier, reduceMotion)`：唯一持有偏好桥、系统铃声桥、观测桥与 `B3SettingActions` 侧效契约的位置。读 SP / 系统态 / 静态快照组装 state，实现全部动作落盘 / 侧效；我的页 `MyProfileScreen` 二级覆盖层由直挂屏幕改为挂本桥。
- 纯状态 `B3SettingUiState` + 动作 `B3SettingAction`：纯 JVM 数据契约，零 Android / Compose 依赖，快照直接构造。
- 偏好桥 `B3PrefBridge.kt` 未改：`rememberB3Boolean / String / Int` 仍由宿主桥调用，监听重组刷新 state。

### 1.3 值来源 → state 字段对照

- `themeMode`（SP `themeMode`，缺省 `"0"`）→ `B3SettingUiState.themeMode`。
- `fontScale`（SP `fontScale`，缺省 0；非正回落 10，钳制 8–16）→ `B3SettingUiState.fontScale`。
- `fontFolder`（SP `fontFolder`，未知 / 空串回落首项）→ `B3SettingUiState.fontFolder`。
- `webDavUrl / webDavAccount / webDavPassword`（SP，缺省 null）→ 同名字段。
- `sfxModeCode`（SP `sfxMode`，缺省 `SfxMode.DEFAULT.code`）→ `B3SettingUiState.sfxModeCode`。
- `sfxVolume`（SP `sfxVolume`，缺省 `SfxPlaybackEntry.DEFAULT_VOLUME`）→ `B3SettingUiState.sfxVolume`。
- `sfxRingerLabel`（系统铃声态经 `SfxPlaybackHint.ringerLabel` 映射后填入；屏内不读音频服务）→ `B3SettingUiState.sfxRingerLabel`。
- `sfxWired`（`SfxPlaybackWiring.isWired()` 快照）→ `B3SettingUiState.sfxWired`。
- `sfxDiagnostics`（`SfxPlaybackWiring.diagnostics()` 只读快照）→ `B3SettingUiState.sfxDiagnostics`。
- `inscription`（`ShareCardSettings.inscription()` 快照）→ `B3SettingUiState.inscription`。
- 三枚开关当前态（`enableMangaEInk` / `noAnimScrollPage` / `enableMangaGray`，均缺省 false）→ `B3SettingUiState.switches`。
- `webDavTestSummary`（测试连接结果文案，null = 未测试）→ `B3SettingUiState.webDavTestSummary`；宿主动作回调内回写。
- `sfxHint`（最近一次试听降级原因，放行 null）→ `B3SettingUiState.sfxHint`；宿主本地持有，重组进 state。
- `query`（搜索词，页面态不落盘）→ `B3SettingUiState.query`，屏内 `rememberSaveable` 镜像，变更同时发 `QueryChange`。
- `appearance`（DEFAULT / EINK / DARK）：宿主由 themeMode 映射（`2`→DARK、`3`→EINK、其余 DEFAULT）；快照帧直接指定。

## 二、state 字段清单（`B3SettingUiState.kt`）

- `query: String = ""` — 搜索词；空 / 纯空白零过滤。
- `appearance: B3Appearance = DEFAULT` — 外观变体：DEFAULT / EINK / DARK。
- `themeMode: String = "0"` — 主题模式落盘值 0–3。
- `fontScale: Int = 10` — 字号，已钳制 8–16。
- `fontFolder: String = "默认宋体"` — 阅读字体档位。
- `webDavUrl: String? = null`
- `webDavAccount: String? = null`
- `webDavPassword: String? = null`
- `sfxModeCode: Int = SfxMode.DEFAULT.code` — 音效三态码。
- `sfxVolume: Int = SfxPlaybackEntry.DEFAULT_VOLUME` — 音量档 0–100。
- `sfxRingerLabel: String = ""` — 系统铃声可读文案。
- `sfxWired: Boolean = true` — 音效引擎接线态快照。
- `sfxDiagnostics: String = ""` — 一行诊断文案。
- `inscription: String = "落文摘录"` — 分享卡题字。
- `switches: Map<String, Boolean> = emptyMap()` — 键 → checked；缺键回落各行 def。
- `webDavTestSummary: String? = null` — R9 测试连接文案。
- `sfxHint: String? = null` — 试听降级原因。
- 派生：`switchChecked(key, def)` 查表兜底。

动作契约 `B3SettingAction` 共 24 枚：`QueryChange`、`SwitchToggle`、`PickThemeMode`、`PickFontFolder`、`ConfirmFontScale`、`ResetFontScale`、`SaveWebDavUrl`、`SaveWebDavAccount`、`SaveWebDavPassword`、`TestWebDav`、`OpenUrl`、`BackupNow`、`ClearCache`、`ClearWebViewData`、`ShrinkDatabase`、`TapSfxFeedback`、`PickSfxMode`、`SetSfxVolume`、`PickInscription`、`OpenSkyActivity`、`OpenReplayActivity`、`OpenReaderCorePanel(route)`、`OpenBackupToolPanel(route)`、`OpenDiagPanel(route)`。三族面板导航动作在纯屏幕内拦截到本地槽位，宿主不渲染面板本体。

## 三、规格对照表（`docs/研究/视觉验收/视觉验收清单.tsv` 设置相关条目）

判定：符合 / 部分符合 / 不符合 / 缺实现。锚点格式：`TSV:<行号>`（清单文件行号，可回源），括号内为清单第 5 列所引规格源。规格源：`docs/视觉规格包/02-屏规格/S01.md`。

1. TSV:346（源 视觉族:1261 / S01:L7）栅格 — 页面边距 `sp_16`、分组间距 `sp_24`、设置行高 56dp（触控 ≥48dp）、行内左右 `sp_16`、1px `GlobeTokens.colorDivider` 分隔。现状：行内左右 12dp（`SettingRowCard` horizontal padding）、行高 `heightIn(min = 48dp)`、组末留白 `groupGap` 16dp、分隔线走行卡内云灰细线。判定：部分符合（行高 / 边距 / 组距与定值有差值；触控 48dp 下限在位）。
2. TSV:347（源 视觉族:1262 / S01:L8）— 分组标题与首行 `sp_8`；行右侧值距右缘 `sp_16`。现状：`GroupHeader` 底 padding 8dp 在位；行右内边距 12dp 差值。判定：部分符合。
3. TSV:348（源 视觉族:1263 / S01:L12）— 分组标题 `CardTokens.text12` / `TEXT_SECONDARY`。现状：`GroupHeader` 标题字阶 / 色档待核（取石青系）。判定：部分符合。
4. TSV:349（源 视觉族:1264 / S01:L13）— 行标题 `text14` / `ink`；右侧值 `text12` / `TEXT_SECONDARY`。现状：`SettingRowCard` 标题 text14 ink、值 text12 stoneBlue。判定：符合。
5. TSV:350（源 视觉族:1267 / S01:L22）加载态 — 三行骨架条（`skeletonShade`，行高 56dp，条宽 60%，光带周期 `skeletonBandPeriodMs`）。现状：无骨架分支。判定：缺实现。
6. TSV:351（源 视觉族:1268 / S01:L26）错误态 — 单项读取失败右侧 40dp 提示块（1px cinnabar 描边 + type_12 文案位），行仍可点。现状：无失败提示块。判定：缺实现。
7. TSV:352（源 视觉族:1272 / S01:L38）— 行分隔线定值 `GlobeTokens.colorDivider`。现状：行卡内云灰细线，成员待对齐。判定：部分符合。
8. TSV:353（源 视觉族:1273 / S01:L39）— 行标题 / 值字阶 `text14` / `text12`。现状：同定值。判定：符合。
9. TSV:354（源 视觉族:1274 / S01:L40）— 卡片圆角 `cardRadius` / 间距 `cardGap`。现状：设置行按 F-53 豁免无卡片框，不套 Material 卡片；圆角 / 间距口径不适用。判定：不适用。
10. TSV:712（源 切片族:1742 / 四层框架:L42）材质 — `subtle border` 云灰细线分隔分组，不套 Material 卡片。现状：行底细线分隔，无卡片框 / 阴影。判定：符合。
11. TSV:713（源 切片族:1743 / 四层框架:L43）动效 — 开关 `spring` 弹动、列表项点击 120ms 朱砂反馈。现状：开关走 `SettingToggle` 既有插值；行点击走默认 `clickable`，未接 120ms 朱砂浸染手势。判定：部分符合。
12. TSV:714（源 视觉族:1265 / S01:L14）危险行 — 标题 `CardTokens.cinnabar`（只许纸白底，4.72:1）。现状：危险行 `danger = true` 已标记，`SettingRowCard` 无 danger 上色入参，标题仍 ink。判定：不符合。
13. TSV:715（源 视觉族:1266 / S01:L18）空分组 — 分组内无项时保留标题与纸底，卡片高 96dp，居中 type_12 一行次要文案。现状：整屏无命中落 `InkEmptyState`，无空分组 96dp 卡。判定：缺实现。
14. TSV:716（源 视觉族:1271 / S01:L37）— 页面纸底 `CardTokens.cardPaper`。现状：`EasternTokens.paper`（同纸白族）。判定：符合。
15. TSV:1094（源 视觉族:1275 / S01:L41）— 状态切换动效 `duration.d_120` 配 `curve_scrim`。现状：开关 / 行点击动效未回 d_120 / curve_scrim。判定：不符合。
16. TSV:1927（源 视觉族:1276 / S01:L42）长文案截断 — 按 `03-文本规则.md` R-01。现状：行卡值位换行 / 截断口径沿用共享行卡，未在本屏另造截断规则。判定：部分符合（归共享行卡批次复核）。
17. TSV:106（源 视觉族:682 / 屏面对账:L52）审计条目 — S01 设置页 ← D25 设置 Tab。现状：我的页二级覆盖层挂 `B3SettingHost`，槽位在位。判定：符合（挂接在位）。
18. TSV:138（源 视觉族:1233 / D29:L13）设置行卡 — 标题 `text14`、右侧值 `text12` / `TEXT_SECONDARY`，不套阴影、不用 `cardRadius`（F-53 豁免）。现状：共享行卡口径在位。判定：符合。

## 四、三帧说明（`screenshot/src/test/java/io/legado/app/ci/screenshot/SettingsSnapshotPartA.kt`）

- `settingsDefault`：常规默认态。themeMode 跟随系统；三枚墨水屏开关均关；WebDAV 未填、未测试连接；铃声 / 诊断文案取静态缺省标签；空动作回调。
- `settingsEink`：墨水屏态。`appearance = EINK`、themeMode `"3"`；`enableMangaEInk` / `noAnimScrollPage` / `enableMangaGray` 三开关开；`reduceMotion = true`。
- `settingsDark`：深色态。`appearance = DARK`、themeMode `"2"`；开关态与常规一致。
- 三帧全部纯 state 构造，不起 Application / Room / SP / 网络 / 音频服务；不拉起弹层、不进三族面板 / 器谱覆盖层；`renderDomainGroups = false` 不装配数据管理域贡献组。起不来即说明 state 缺字段或屏幕仍挂持久化句柄。
- 已知边界：深色 / 墨水屏的配色反相槽位尚未接入主题 CompositionLocal，三帧纸底 / 字色仍取既有浅色 token；状态位先就位，配色反相归主题批次（见 §六缺口）。

## 五、逐项功能核验（面板上能点的每一项，点了会改什么）

1. 主题模式（导航行）：单选盘 → `PickThemeMode(value)` → 宿主 `putPrefString(themeMode)`；桥重读后主题标签刷新。真改画面：行右侧摘要。
2. 字体大小（导航行）：数字盘 → `ConfirmFontScale(value)` 落盘 `fontScale`；`ResetFontScale` 回 10。真改画面：行右侧数值；宿主侧钳制 8–16。
3. 阅读字体（导航行）：单选盘 → `PickFontFolder(value)` 落盘 `fontFolder`；《左传》预览行摘要随档位刷新。
4. 分享卡题字（导航行）：文本盘 → `PickInscription(value)` → `ShareCardSettings.setInscription`；行摘要回填题字。
5. 《左传》预览（说明行）：不可点，无动作；仅随字体档位文案变化。
6. 音效引擎未就绪（条件说明行）：仅 `sfxWired=false` 时出现；不可点。
7. 音效反馈（导航行）：`TapSfxFeedback` → `SfxPlaybackEntry.cycleMode()` 落盘三态、音量桥 `toggle()` 观测跟随、回写降级提示；行摘要在 全响 / 仅音效 / 已静音 间循环并附提示。
8. 音效档位（导航行）：单选盘 → `PickSfxMode(code)` → `selectMode` 落盘三态 + 试听提示；摘要刷新。
9. 音效音量（导航行）：音量滑杆目标 → `SetSfxVolume(level)` → `setVolume` 钳制落盘 `sfxVolume` + 即时试听；摘要 `N% · 滑杆` 刷新。
10. 系统铃声态（说明行）：不可点；文案随宿主监听的系统铃声态刷新。
11. 音效状态（说明行）：不可点；一行诊断随宿主快照刷新。
12. 墨水屏模式（开关）：`SwitchToggle(enableMangaEInk, next)` 落盘；开关拇指 / 轨道态随 state 翻转。
13. 关闭翻页动画（开关）：`SwitchToggle(noAnimScrollPage, next)` 落盘。
14. 黑白灰配色（开关）：`SwitchToggle(enableMangaGray, next)` 落盘。
15. 阅读核心面板 9 行（导航行）：`OpenReaderCorePanel(route)` 屏内挂起 `ReaderCorePanelHost` 覆盖层；返回键收面板。
16. 星图（导航行）：`OpenSkyActivity` → 宿主 `startActivity(SkyActivity)`。
17. 战役回放（导航行）：`OpenReplayActivity` → 宿主 `startActivity(ReplayActivity)`。
18. WebDav 服务器地址（文本行）：文本盘 → `SaveWebDavUrl(value)` 落盘 + `saveWebDavConfig()` 刷新授权；行摘要回填。
19. WebDav 账号（文本行）：`SaveWebDavAccount(value)` 同上。
20. WebDav 密码（文本行）：`SaveWebDavPassword(value)` 同上；摘要按长度打码 `•`。
21. 测试连接（导航行）：`TestWebDav` → 宿主跑 `AppWebDav.getBackupNames()`，结果回写 `webDavTestSummary`（已连接 / 无法连接，检查地址和密码）。真改画面：行右侧状态文案。
22. 推荐：坚果云 WebDAV（导航行）：`OpenUrl(https://www.jianguoyun.com/)`；无浏览器回落 toast。
23. 备份（导航行）：`BackupNow` → 本地备份 `Backup.backupLocked`；成功 / 失败 toast + 音效。
24. 从备份文件恢复（说明行）：不可点；文件选择契约未接（缺口 §六）。
25. 备份工具面板 3 行（导航行）：`OpenBackupToolPanel(route)` 屏内挂起 `BackupToolPanelHost`。
26. Google TTS 推荐（导航行）：`OpenUrl(Play 详情页)`。
27. 清理缓存（危险行）：确认盘 → `ClearCache` → 清书籍图片 / 字体缓存目录。
28. 清除 WebView 数据（危险行）：确认盘 → `ClearWebViewData` → 清 WebView / hws_webview 目录，3 秒后重启。
29. 压缩数据库（危险行）：确认盘 → `ShrinkDatabase` → `VACUUM`。
30. 诊断面板 2 行（导航行）：`OpenDiagPanel(route)` 屏内挂起 `DiagnosticPanelHost`。
31. 搜索框：`QueryChange` 本地过滤分组；无命中落空态。

核验结论：上表 1–31 行中，导航 / 开关 / 文本 / 确认类可点项均有对应动作并落到宿主侧落盘 / 侧效 / 面板槽位；5 枚说明行（《左传》预览、音效引擎未就绪、系统铃声态、音效状态、从备份文件恢复）按只读设计不挂动作。未发现「点了没反应」的已接线项。

## 六、缺口（不假装已修）

1. 深色 / 墨水屏配色反相：`EasternTokens` / `CardTokens` 为静态浅色常量，无主题 CompositionLocal 色槽；`appearance` 状态位已就位，但深底 / 灰度反相渲染待主题批次接入。三帧当前只证明离线可渲染，不代表深色像素已对。
2. 危险行朱砂标题未上色：`danger` 已传递，`SettingRowCard` 缺 danger 标题色入参；需共享行卡补色档（跨组件改动，归卡片批次）。
3. 骨架加载态（TSV:1267）、单项失败提示块（TSV:1268）、空分组 96dp 卡（TSV:1266）未实现。
4. 动效口径偏差：开关未回 spring / d_120 + curve_scrim；行按压 120ms 朱砂浸染手势未接入行卡。
5. 栅格偏差：行高 48→56dp、行内左右 12→16dp、组距 16→24dp、分组标题字阶与色档对齐，待行卡 / 标题组件批次统一收口。
6. 墨水屏「关粒子 / 关 3D」无既有偏好键，无开关行（`b3EInkOptions` landed=false），待地图 / 沙盘批次落键位。
7. 数据管理贡献组（`b3DataManageGroup`）内部自读 Context / Room / IO 桥，未随本批上提；离线帧以 `renderDomainGroups=false` 排除，其自身解耦归数据管理批次。
8. 备份恢复文件选择契约未接；字体档位选中后阅读器正文消费链归阅读批次。
9. 音效音量滑杆目标 `SfxVolume` 在本壳无独立槽位（闸门按不可开收口），滑杆弹层归声音分区 / 面板宿主。

## 七、二阶 / 三阶影响推演

1. 宿主挂接：我的页 `MyProfileScreen` 二级覆盖层由直挂纯屏幕改挂 `B3SettingHost`；旧 `ConfigActivity` 仍属 F-73 冻结半成品，未改动，待设置验收通过后按三口径扫描删除。
2. 状态回读：开关 / 单选 / 字号 / 音量落盘后由偏好桥监听重组，state 刷新驱动行摘要与开关态；三态与底栏仍走同一 `sfxMode` 键，双向同步口径不变。
3. 快照回归：纯屏幕不再依赖 Application 初始化，`:screenshot` 模块可直接构造；后续补弹层态 / 空分组态帧时沿用本批 state + 空回调口径。
4. 共享行卡改动面：危险色 / 栅格 / 按压反馈若在 `SettingRowCard` 统一收口，影响所有使用该卡的设置类行；改动需连带复核其它调用方，不在本批擅动共享组件。
5. 无兼容层残留：旧 Groups 的 Composable 偏好读取路径已移除，未保留第二份 SP 直读旁路；动作契约 24 枚穷尽，宿主 when 无 else 兜底。
6. 面板槽位仍在屏内：三族面板 Host 仅在路由非空时叠渲染，离线帧路由全空，不触碰面板内部桥；后续面板批次解耦时再评估槽位是否上提宿主。

## 八、纪律自证

- 本地编译禁令：未执行 `gradlew` / `gradle` / `javac` / `kotlinc`；编译与单测结果以云端 CI 为准。
- 仓库操作禁令：未 checkout / worktree / merge / reset / 仓库内 `rm`（`rm -f` 仅按口径清临时索引 `idx-ST`）；未动 `refs/heads/main`；未 push 远端。
- 批次边界：未改设置项默认值；未改 `PreferKey` 键位；未动旧 `ConfigActivity` 冻结壳；未放宽既有单测断言；未加 `@Ignore`。
- 契约测试跟随搬迁：`Patch142WiringContractTest` 中「设置分组持有音量桥 / 设置提示桥」断言的源码指针由 `B3SettingGroups.kt` 改指新宿主桥 `B3SettingHost.kt`；四条断言（声明持有 volumeBridge / settingHintBridge、调用 `.toggle()` / `.input(...)`）原文保留、未放宽；桥持有与调用事实在宿主桥内一一对应。
- 索引组装口径：`GIT_INDEX_FILE=docs/研究/接线/工作区/idx-ST` → `rm -f` 索引 → `git read-tree main` → 差异面取 `git diff --name-only $(git merge-base main <theirs>) <theirs>` → 每件 `B=$(git rev-parse '<theirs>:<path>')`（新件 `git hash-object -w` 取 blob）→ `git update-index --add --cacheinfo 100644,$B,<path>` → `git write-tree` → `git commit-tree $T -p main -m "..."`（单父）→ `git update-ref refs/heads/integ/ST $C`。
- 复扫命令：`git -c core.quotePath=false diff --name-only main refs/heads/integ/ST`。
- 本批改动面：
  - 新增 `app/src/main/java/io/legado/app/ui/config/b3/B3SettingAction.kt`
  - 新增 `app/src/main/java/io/legado/app/ui/config/b3/B3SettingUiState.kt`
  - 新增 `app/src/main/java/io/legado/app/ui/config/b3/B3SettingHost.kt`
  - 改写 `app/src/main/java/io/legado/app/ui/config/b3/B3SettingGroups.kt`
  - 改写 `app/src/main/java/io/legado/app/ui/config/b3/B3SettingScreen.kt`
  - 改写宿主调用 `app/src/main/java/io/legado/app/ui/main/my/MyProfileScreen.kt`
  - 新增 `screenshot/src/test/java/io/legado/app/ci/screenshot/SettingsSnapshotPartA.kt`
  - 注释留痕 `screenshot/src/test/java/io/legado/app/ci/screenshot/MainShellSnapshotTest.kt`
  - 契约测试指针跟随搬迁 `app/src/test/java/io/legado/app/ui/main/search/Patch142WiringContractTest.kt`（断言未放宽）
