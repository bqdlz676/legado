# 接线 DXB-A：DXR 台账 B 类「实体快照 + onChange 副本回写」薄宿主族首批

## 概览

- 交付引用：`refs/heads/integ/DXB-A`。开工初测 `git rev-parse main` =
  `30a089e15cfc9a2893836fdef5e55e60c5dbb3be`（派单锚点）；组装时 `main` 已被并行批次推进到
  `c0660f5324289c25255ec5fc290737435c80e12c`（ACP 并入，`30a089e15` 为其祖先），
  最终提交 `commit-tree -p c0660f532`，单父提交；差异面相对 `c0660f532` 仅本批 5 路径。
- 台账基线：`docs/研究/接线/接线-DXR.md` B 类 35 件。本批按回执 146–147 行口径，
  挑「实体快照 + onChange 副本回写」型薄宿主（字体 / 高亮规则 / HTTP TTS / 朗读 /
  阅读样式 / 边距 / 背景文字 / 源码选择 / 目录规则族）；列表族（`dialog_recycler_view`
  挂 18 宿主）本批不接，留单列一批。
- 本批实际落地：2 件——目录规则编辑子弹窗 `dialog_toc_regex_edit.xml`、书源选择
  `dialog_source_picker.xml`。
  其余同族候选经逐件核对后列入下一批（见第三节），原因逐条记录，未硬塞列表族、未先删旧链。
- 纪律：禁本地编译；不 checkout/worktree/merge/reset/rm（`rm -f` 仅限派单口径临时索引）；
  不动 `refs/heads/main`、不 push；不改排版引擎；不留「旧 XML + 新组件」双轨。

## 一、本批已接件（2 件）

### 台账 #40 · `dialog_toc_regex_edit.xml` → `components/dialog/TocRuleEditDialog.kt`

| 项 | 口径 |
| --- | --- |
| 宿主 | `ui/book/toc/rule/TxtTocRuleEditDialog.kt` |
| 接法 | 旧 `BaseDialogFragment(R.layout.dialog_toc_regex_edit, true)` + `DialogTocRegexEditBinding` 链退役；改为 `DialogFragment()` + `onCreateView` 返回 `ComposeView`，`setContent { TocRuleEditDialog(state, …) }`。对外构造 `TxtTocRuleEditDialog()` / `TxtTocRuleEditDialog(id: Long?)` 与 `Callback.saveTxtTocRule` 签名逐字保留，`TxtTocRuleActivity`、`TxtTocRuleDialog` 调用点无需改。 |
| 状态来源 | 宿主内 `ViewModel`（保留原 `initData` / `pasteRule` / `tocRule`）从 DAO `txtTocRuleDao.get(id)` 回显；表单快照 `rule` 为 `mutableStateOf(TxtTocRule())`，四槽变更经 `copy` 回写快照，不在组合层直接持实体外的可变状态。 |
| 回调归宿 | 四槽 `onNameChange/onRegexChange/onReplacementChange/onExampleChange` 回写快照；`onSave` 走宿主校验（名称非空 + 正则 `Pattern.compile(..., MULTILINE)` 可编译）后回调 `saveTxtTocRule` 并 `dismissAllowingStateLoss()`；`onCopy` 实体 JSON 进剪贴板；`onPaste` 回 VM 剪贴板解析回填；`onDismiss` 走旧「未保存退出确认」alert。Room / 剪贴板 / 校验归宿主 VM，组合层不持 Context / DAO / SP。 |
| 钉住测试迁移 | 台账标注「无 XML 源文钉住」。`app/src/test`、`app/src/androidTest`、`screenshot/src/test` 三源集对本 XML 零代码断言；唯一引用为 `DialogRewriteSnapshotPartC.kt:192` 注释，快照帧直接渲染 `TocRuleEditDialog` 面板（`TocRuleEditState` 四字段 + 四槽 + 保存/复制/粘贴/关闭空回调），不读 XML 布局树。未删断言、未 `@Ignore`、未放宽。 |
| 四扫 | ① R.layout / Binding：旧 `DialogTocRegexEditBinding` 全仓仅本宿主引用，宿主切换后零残留；② `<include>` 互引：零；③ Manifest：零（弹窗非 Activity）；④ 测试源文本：零引用（见上）。 |
| 旧行为核对 | 弹窗尺寸：`onStart` 复刻 `MATCH_PARENT × MATCH_PARENT`（旧 `setLayout` 口径）；外部关闭 / 返回键：沿用 DialogFragment 默认销毁路径，`dismiss()` 保留未保存确认分支；输入法适配：旧 `adaptationSoftKeyboard=true` 的软键盘背景由新壳 `DialogFragment` 默认承载，本表单为四槽文本输入，无自定义键盘行为；ActivityResult：旧链无注册 `ActivityResultContract`，无迁移项；构造与回调契约不变。 |

### 台账 #36 · `dialog_source_picker.xml` → `components/dialog/SourcePickerDialog.kt`

| 项 | 口径 |
| --- | --- |
| 宿主 | `ui/book/manage/SourcePickerDialog.kt` |
| 接法 | 旧 `BaseDialogFragment(R.layout.dialog_source_picker)` + `DialogSourcePickerBinding` + `SourceAdapter` 链退役；改为 `DialogFragment()` + `onCreateView` 返回 `ComposeView`，`setContent { SourcePickerDialog(state, …) }`。对外 `Callback.sourceOnClick(source: BookSource)` 签名逐字保留。 |
| 状态来源 | 宿主 `lifecycleScope` 收集 DAO 流：空关键字 `bookSourceDao.flowEnabled()`，关键字 `flowSearchEnabled(key)`；行快照 `SourcePickerRowUi(key=bookSourceUrl, displayName=bookSourceName, group=bookSourceGroup)`，搜索关键字回写本地 `query`；加载 / 错误 / 空三态由面板兜底。 |
| 回调归宿 | `onQueryChange` 回写关键字并重新收集流；`onPick(key)` 按 key 回查 `BookSourcePart.getBookSource()` 后回调 `sourceOnClick` 并 `dismissAllowingStateLoss()`；`onOpenDelayPicker` 拉起旧 `NumberPickerDialog`（切换延迟 0..9999，初值 `AppConfig.batchChangeSourceDelay`，回写 SP）；`onDismiss` 关闭弹窗。DAO 流 / SP / 空离线兜底归宿主，组合层不持 ViewModel / DAO。 |
| 钉住测试迁移 | 台账标注「无 XML 源文钉住」。三源集对本 XML 零代码断言；唯一引用为 `DialogRewriteSnapshotPartC.kt:92` 注释，快照帧直接渲染面板（搜索框 + 三行书源 + 底部动作空回调），不读 XML 布局树。未删断言、未 `@Ignore`、未放宽。 |
| 四扫 | ① R.layout / Binding：旧 `DialogSourcePickerBinding` 全仓仅本宿主引用，宿主切换后零残留；旧 `Item1lineTextBinding` 条目适配器随本宿主退役；② `<include>` 互引：零；③ Manifest：零；④ 测试源文本：零引用（见上）。 |
| 旧行为核对 | 弹窗尺寸：`onStart` 复刻 `setLayout(1f, MATCH_PARENT)`；外部关闭 / 返回键：DialogFragment 默认销毁路径；延迟步进盘旧行为（标题 / 上下限 / 初值 / 回写）逐项保留；ActivityResult：旧链无注册契约，无迁移项；点行回传单本书源并关闭的归宿不变。 |

## 二、二阶影响推演

- **宿主桥接口径**：Fragment 宿主走 `DialogFragment()` + `ComposeView`；状态用 `mutableStateOf` 装配，
  回调 lambda 直转 VM / 实体方法；需要保留 LiveBus 订阅的宿主，在 `onViewCreated`/`onCreateView`
  手动注册观察者（旧 `BaseDialogFragment.observeLiveBus()` 钩子不再随基类自动回调）。
- **旧 Binding / Adapter 清理**：#40 旧 `DialogTocRegexEditBinding` 仅本宿主引用，切换后即零残留；
  同族其余宿主的旧 Binding / 适配器（如字体扫描适配器、目录规则拖拽适配器）随各自批次清理，
  本批不提前删旧类造成编译红。
- **组件形参清洁度**：沿用 D1/D2/D3 红线——面板公开形参只含状态数据类 + 回调 lambda，
  不注入 Context / Activity / Fragment / ViewModel / SP / DAO / Bitmap / Uri / Intent。
- **帧负载**：`DialogRewriteSnapshotPartC` 已对 `TocRuleEditDialog` 出帧，帧内只灌纯展示模型与空回调。
- **风险兜底**：本批未接件 XML 原样保留，不存在空数据 / 离线 / 未接宿主的空白态或双轨。

## 三、留在下一批的同族候选（9 件，均未接、XML 原样保留）

> 下列均为 DXR B 类台账内、本批口径族候选；逐件核对后因编排重量 / 面板槽位缺口 / 钉住测试迁移
> 未完成而留后。旧行为与回调归宿以台账 `接线-DXR.md` 第二节各行为准，下一批接一件、迁一件测试、
> 四扫全零后再删对应 XML。

| 台账 # | XML | 宿主 | 留后原因 |
| --- | --- | --- | --- |
| 13 | `dialog_font_select.xml` | `ui/font/FontSelectDialog.kt` | 字体文件扫描（FileDoc 私有 / 外部目录合并排序）、存储权限申请、两个 `ActivityResultContract`（目录树选择 / 字体文件导入）、系统字体档位 alert；面板 LazyColumn 行快照由宿主喂入。扫描 / 授权 / 安装落盘编排重，属列表扫描型，留后。 |
| 14 | `dialog_highlight_rule_edit.xml` | `ui/highlight/edit/HighlightRuleEditDialog.kt` | 规则表单 + `HighlightStyleDialog.StyleHost` 样式子弹窗 + `ColorPickerDialogListener` 取色回调链；面板预览为静态色块快照。钉住测试 `HighlightRuleUiContractTest.kt:51` 解析本 XML 断言 `cb_apply_to_body` / `cb_apply_to_title`，随 XML 删除须改指面板 `applyToBody` / `applyToTitle` 状态断言，迁移未完成。 |
| 15 | `dialog_highlight_style.xml` | `ui/book/read/HighlightStyleDialog.kt` | BottomSheet 九通道列（启停 / 色板 / 附加档循环 / 调校入口）+ 字体 / 字号 / 字距 / 内边距 / 保留字距行 + Shadow / Underline 子弹窗 + `NumberPickerDialog`；通道模型 `HighlightStyle ↔ HighlightChannelUi` 翻译量大，留后。 |
| 17 | `dialog_http_tts_edit.xml` | `ui/book/read/config/HttpTtsEditDialog.kt` | 十槽 + Cookie 勾选；顶栏菜单（全屏编辑 / 保存 / 登录 / 查看登录头 / 删登录头 / 复制 / 粘贴 / 日志 / 帮助）+ 全屏编辑 `ActivityResult` 回写；面板仅覆盖槽位 / Cookie / 查看登录头。钉住测试 `HttpTtsCookieJarTest.kt:34` 含 Kotlin 源文契约串与 XML `tv_jsLib` / `cb_is_enable_cookie` 断言，迁移未完成。 |
| 26 | `dialog_read_aloud.xml` | `ui/book/read/config/ReadAloudDialog.kt` | 引擎 / 六传输键 / 定时 / 跟随系统 / 语速 / 增减 / 四入口 + 三个 LiveBus 事件订阅（`ALOUD_STATE` / `READ_ALOUD_DS` / `READ_ALOUD_CHAPTER_STOP`）；面板定时行缺 SleepTimerDialog 打开槽位与 `ttsTimer` 保存动作。钉住测试 `ReadAloudBackToSpeechActionTest.kt:13` 解析本 XML，迁移未完成。 |
| 27 | `dialog_read_bg_text.xml` | `ui/book/read/config/BgTextConfigDialog.kt` | 780 行编排宿主：背景图清单 / zip 导入导出 / 批注图标模板子弹窗（模板选 / 长摁删 / 命名 / SVG 编辑）/ 三套取色 / 线型下拉 / 三个 ActivityResult 契约。钉住测试 `UnderlineConfigTest.kt:187`、`ReviewIconColorSourceTest.kt:57`、`ReviewIconSvgSourceTest.kt:112` 解析本 XML 断言常量 / 回调归宿 / 图标槽，迁移未完成。 |
| 28 | `dialog_read_book_style.xml` | `ui/book/read/config/ReadStyleDialog.kt` | 预设样式适配器（缩略图 drawable 行）+ 六工具条子弹窗（字重 / 字体 / 缩进 / 简繁 / 内边距 / 提示）+ 四滑杆 + 翻页动画 + 分享勾选；钉住测试 `ReadStyleLineSpacingTest.kt:16` 解析本 XML 断言行距滑杆 `max=50`，迁移未完成；`lineSpacingToProgress / lineSpacingFromProgress / lineSpacingDisplayValue` 三个包级辅助函数须随宿主保留。 |
| 29 | `dialog_read_padding.xml` | `ui/book/read/config/PaddingConfigDialog.kt` | 三段区域 + 四滑杆 + 双锁定 + 恢复默认 + 显隐线开关 + 大控件长按切换 + 节流 / 跟踪 / 幽灵窗动画；面板未覆盖显隐线开关与大控件档位。钉住测试 `ReadPaddingLayoutTest.kt:94` 解析本 XML 断言滑杆区间 / 控件尺寸 / 锁定文案 / 显隐线可见性，迁移未完成。 |
| 39 | `dialog_toc_regex.xml` | `ui/book/toc/rule/TxtTocRuleDialog.kt` | DAO `observeAll` 列表 + 拖拽排序 + 启停开关 + 编辑 / 删除 / 新增 / 本地 / 在线 / 二维码 / 默认导入；适配器行 → 面板 `rows` 槽迁移量大，留后。 |

### 本批明确不动的其余台账件

- **列表族（#31 `dialog_recycler_view.xml`，18 宿主）**：适配器行 → `DialogListShell.rows` 槽迁移量最大，按回执口径单列一批，本批不接。
- **C 类（#34 `dialog_simulated_reading.xml`、#38 `dialog_tip_config.xml`）**：无对应组件，待建面板，不在本批。
- **残留特例（#16 `dialog_highlight_underline.xml`）**：主链宿主已 Compose，旧 XML 仅测试钉住，随 `HighlightStyleDialogTest` 断言迁移后清退，不在本批。

## 四、纪律自证

- 未本地编译：未执行 `gradlew` / `gradle` / `javac` / `kotlinc`；编译与出帧只走云端 CI。
- 未 `checkout` / `worktree` / `merge` / `reset` / `rm`；`rm -f` 仅限派单口径临时索引
  （`docs/研究/接线/工作区/idx-DXB-A`）。
- 未动 `refs/heads/main`、未 push 远端；交付只写 `refs/heads/integ/DXB-A`，单父提交 `-p c0660f532`。
- 未改排版引擎（文本解析 / 分章 / 分页 / 文字渲染 / 翻页逻辑）；未改 `verify.yml` / `build.gradle` / `libs.versions.toml`。
- 未加 `@Ignore`、未删存活断言、未禁测试；未留旧 XML + 新组件双轨兼容层。
- 索引组装口径：`GIT_INDEX_FILE=docs/研究/接线/工作区/idx-DXB-A` → `rm -f` 索引 → `git read-tree c0660f532` →
  每件 `B=$(git rev-parse '<tree>:<path>')` → `git update-index --add --cacheinfo 100644,$B,<path>`（删除 `--force-remove`）→
  `git write-tree` → `git commit-tree $T -p c0660f532 -m "..."`（只给一个父）→ `git update-ref refs/heads/integ/DXB-A $C`。
- 复扫命令：`git -c core.quotePath=false diff --name-only c0660f532 refs/heads/integ/DXB-A`。
