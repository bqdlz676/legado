# 接线 ACP1：两件未钉住 activity 旧壳 Compose 化（qrcode_capture / txt_toc_rule）

## 概览

- 承接台账：`docs/研究/接线/接线-ACP.md` 第 7 件（`activity_qrcode_capture.xml`）、第 9 件（`activity_txt_toc_rule.xml`）。
- 基线：`git rev-parse main` 实测 = `fc0321724fd10959029f3518323d40f9c5e2b0dc`（派单锚点写 `c0660f532`；会话期间 main 经 ADPM2 / DXB-A 并入前移，以实测 HEAD 为单父；两件宿主与两件布局自 `c0660f532` 起无漂移，仅 `TxtTocRuleEditDialog.kt` 被其他批次改动，本批未触碰）。
- 交付引用：`refs/heads/integ/ACP1`；单父提交 `commit-tree -p <main>`。
- 本批树变更：2 个宿主 Kotlin 壳转 Compose 入口；2 件 activity XML 按四扫删除；本回执 1 件。未改 Manifest、菜单、适配器、弹窗、测试与排版引擎。
- 索引口径：`GIT_INDEX_FILE=docs/研究/接线/工作区/idx-ACP1` → `rm -f` 临时索引 → `git read-tree <main>` → 新宿主 `hash-object -w` + `update-index --add --cacheinfo 100644,<blob>,<path>` → 删除件 `--force-remove` → `git write-tree` → `git commit-tree $T -p <main>`（只给一个父）→ `git update-ref refs/heads/integ/ACP1 $C`。

## 一、逐条台账

### 1. `activity_qrcode_capture.xml` —— 扫码页（相机预览面 Fragment 活链保留）

- **XML**：旧 `LinearLayout(vertical)` > `TitleBar`（title=`scan_qr_code`）+ `FrameLayout`（`fl_content`）；本批删除。
- **宿主**：`app/src/main/java/io/legado/app/ui/qrcode/QrCodeActivity.kt`。
- **转法**：`BaseActivity<ViewBinding>()`，`isComposeContentView = true`，`renderCompose()` 内 `setContent { ToolPageScaffold(...) { QrCodeCaptureSlot(...) } }`；摘 `ActivityQrcodeCaptureBinding` 委托与 `viewBinding` 装配。相机预览面随 `QrCodeFragment`（zxing `BarcodeCameraScanFragment`）原生表面保留，壳内 `FragmentContainerView`（`View.generateViewId()`）承载 Fragment；Fragment 事务在槽位 `LaunchedEffect` 内 `add(containerId, QrCodeFragment(), tag).commitAllowingStateLoss()`，Fragment 生命周期由 FragmentManager 接管。
- **契约**：`selectQrImage(HandleFileContract)`（相册选图，`mode = IMAGE`，解码后 `QRCodeUtils.parseCodeResult` 回调解码）原样保留；`onScanResultCallback(Result?)` 回传 `result` 文本、`setResult(RESULT_OK, intent)` + `finish()` 原样保留；`QrCodeResult` 回传契约不变。
- **生命周期**：旧件即无 `onResume/onPause/onDestroy` 覆写；新壳不新增；Fragment 生命周期交 FragmentManager。
- **返回键**：旧件无显式返回拦截，系统默认 finish；新壳顶栏返回走 `onBackPressedDispatcher.onBackPressed()` 等价收口。
- **菜单**：旧菜单 `qr_code_scan`（`action_choose_from_gallery`）动作迁至 Compose 顶栏 `ToolAction`（图库）；`onCompatCreateOptionsMenu` / `onCompatOptionsItemSelected` 随无 TitleBar 的 Compose 壳退役。
- **四扫**：① 宿主 `ActivityQrcodeCaptureBinding` 委托 1 处已摘，`R.layout.activity_qrcode_capture` 零命中；② include 0；③ Manifest 仅 `.ui.qrcode.QrCodeActivity` 类名入口（`singleTask`），无布局级引用；④ 测试源文本契约 0（`QRCodeUtilsTest` 只测解码工具类，不触宿主）。

### 2. `activity_txt_toc_rule.xml` —— TXT 目录规则页（拖拽 / 多选脚手架随原生 RecyclerView 保留）

- **XML**：旧 `LinearLayout(vertical)` > `TitleBar`（title=`txt_toc_rule`）+ `search_bar`（include `view_search`）+ `FrameLayout` > `FastScrollRecyclerView`（`recycler_view`）+ `SelectActionBar`；本批删除。
- **宿主**：`app/src/main/java/io/legado/app/ui/book/toc/rule/TxtTocRuleActivity.kt`。
- **转法**：`VMBaseActivity<ViewBinding, TxtTocRuleViewModel>`，`isComposeContentView = true`，`renderCompose()` 内 `setContent { ToolPageScaffold(...) { RuleClusterSlot() } }`；摘 `ActivityTxtTocRuleBinding` 委托。拖拽排序 / 多选通道在新侧 Compose 通道补齐前，旧脚手架（`DragSelectTouchHelper` / `ItemTouchCallback`）随原生 `FastScrollRecyclerView` 表面保留；整簇（`SearchView` + RecyclerView + `SelectActionBar`）经 `AndroidView` 工厂程序化装配。搜索态 / 选择集仍由 Activity 与旧适配器持有，不在 Compose 壳下沉第二份状态。
- **契约**：`qrCodeResult(QrCodeResult)`（二维码导入 → `ImportTxtTocRuleDialog`）、`importDoc(HandleFileContract)`（本地文件导入，`txt/json`）、`exportResult(HandleFileContract)`（导出 JSON，含直链上传 / 口令分享 / 复制链接）原样保留。
- **生命周期**：`onResume`（`adapter.upResumed(true)`）、`onPause`（`adapter.upResumed(false)`）保留在 Activity；无 `onNewIntent/onDestroy` 覆写。
- **返回键**：旧件无显式返回拦截；新壳顶栏返回走 `onBackPressedDispatcher.onBackPressed()`。
- **菜单 / 多选条**：顶部菜单 `txt_toc_rule`（添加 / 本地导入 / 在线导入 / 二维码导入 / 导入默认 / 帮助）迁至 Compose 顶栏动作；多选条 `txt_toc_rule_sel`（启用 / 禁用选择 / 分享源 / 导出选择）随原生 `SelectActionBar` 保留；`SearchView` 查询过滤、选择条主动作 `onClickSelectBarMainAction`、`onMenuItemClick`、行回调 `del` / `edit` / `saveTxtTocRule` / `update` / `toTop` / `toBottom` / `upOrder` / `upCountView` 逐条保留。
- **测试耦合核对**：`RuleSelectionShareTest.txtTocSelectionSharesAllRuleFieldsWithoutUnselectedRules` 经 `findViewById(R.id.recycler_view)` 取 `TxtTocRuleAdapter`，走 `dragSelectCallback.onSelectChange` / `selection` / `getItems`。本批保留原生适配器与拖拽 / 多选脚手架，并在程序化装配时回填旧 `recycler_view` 视图 id，既有 androidTest 查找路径与回调链不变。
- **四扫**：① 宿主 `ActivityTxtTocRuleBinding` 委托 1 处已摘，`R.layout.activity_txt_toc_rule` 零命中；② include 0（`view_search` 另被他件复用，布局保留）；③ Manifest 仅 `.ui.book.toc.rule.TxtTocRuleActivity` 类名入口（`singleTop`），无布局级引用；④ 无 XML 文本解析 / 反射加载契约（上述 androidTest 耦合点为视图 id + 原生适配器表面，已随保留面一并保留）。

## 二、二阶 / 三阶影响推演

1. **契约面不漏**：两件 ActivityResult 契约、结果回传码、菜单动作、生命周期回调逐项等价；弹窗跳转（`ImportTxtTocRuleDialog` / `TxtTocRuleEditDialog`）路由不变。
2. **状态边界**：选择集 / 搜索 / 规则流仍由 Activity 与旧适配器持有；Compose 壳不复制数据状态，避免双源不一致。
3. **原生表面互操作槽**：扫码 Fragment、规则列表 RecyclerView 簇分别经 `FragmentContainerView` / `AndroidView` 包裹，工厂内创建并配置原生视图；回调与销毁归宿主编排层，组件内不持原生视图实例、不读 Context / VM / SP / DAO。
4. **删除残留不产生双轨**：旧 Binding 类零引用后删 XML；复扫无 `getIdentifier` 按名动态取布局；空目录不进 git 树。
5. **拖拽 / 多选通道先行约束**：新侧 Compose 拖拽 / 多选补齐前，原生表面不强行 Compose 化导致交互退化；规则行组件迁移留待后续批次随新通道落地。
6. **跨模块联动**：目录 / 导入 / 分享等收口路由不变；本批未动 `ChapterListAdapter`，未动排版引擎（`PageView` / `ViewBookPageBinding` 等保留件不在删除面）。

## 三、纪律自证

- **本地编译禁令**：未执行 `gradlew` / `gradle` / `javac` / `kotlinc`；编译与单测结果以云端 CI 为准。
- **仓库操作禁令**：未 checkout / worktree / merge / reset / 工作树 `rm`（`rm -f` 仅按口径清临时索引 `idx-ACP1`）；未动 `refs/heads/main`；未 push 远端。
- **批次边界**：未改宿主 Kotlin 之外的主源、Manifest、菜单 XML、适配器 / 弹窗、item / dialog / screen / sheet 批次文件；未删测试断言、未 `@Ignore`、未放宽断言；未改 `verify.yml` / `build.gradle`；未动排版引擎。
- **复扫命令**：`git -c core.quotePath=false diff --name-only <main> refs/heads/integ/ACP1`。
