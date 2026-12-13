package io.legado.app.ci.screenshot

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.data.entities.AutoTaskRule
import io.legado.app.ui.autoTask.AutoTaskEditScreen
import io.legado.app.ui.autoTask.AutoTaskEditState
import io.legado.app.ui.autoTask.AutoTaskListState
import io.legado.app.ui.autoTask.AutoTaskScreen
import io.legado.app.ui.book.import.local.ImportBookInkLabels
import io.legado.app.ui.book.import.local.ImportBookInkScreen
import io.legado.app.ui.book.info.BookInfoInkLabels
import io.legado.app.ui.book.info.BookInfoInkScreen
import io.legado.app.ui.book.info.BookInfoInkUi
import io.legado.app.ui.dict.rule.DictRuleListState
import io.legado.app.ui.dict.rule.DictRuleScreen
import io.legado.app.ui.file.FileManageState
import io.legado.app.ui.file.FileManageScreen
import io.legado.app.ui.highlight.HighlightRuleScreen
import io.legado.app.ui.main.chrono.ChronoScreen
import io.legado.app.ui.main.chrono.ChronoViewState
import org.junit.Rule
import org.junit.Test

/**
 * 整屏快照帧 · A 组（任务 / 导入 / 详情 / 词典 / 文件 / 高亮 / 纪年）。
 *
 * 出帧口径与 [BookshelfSnapshotTest] 一致：只灌展示模型与空回调，不起数据库订阅、
 * 不跳转页面、不触平台服务；参数名 / 类型 / 必填逐项对齐主源签名。帧文件名由
 * Paparazzi 按 包名_类名_方法名 生成。
 */
class ScreensSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /** 自动任务编辑页 · 已填草稿态（名称 / Cron / 脚本就位，未保存退出确认未弹）。 */
    @Test
    fun autoTaskEditDraft() {
        paparazzi.snapshot {
            AutoTaskEditScreen(
                state = AutoTaskEditState(
                    draft = AutoTaskRule(
                        name = "校阅草稿",
                        cron = "0 */2 * * *",
                        script = "// 示例脚本",
                        enable = true,
                        enabledCookieJar = true,
                    ),
                ),
                onBack = {},
                onPatch = {},
                onSave = {},
                onDebugSource = {},
                onLogin = {},
                onCopy = {},
                onPaste = {},
                onFullEdit = {},
                onHelp = {},
                onRequestExit = {},
                onDismissConfirmExit = {},
                onConfirmExit = {},
                onDismissHelp = {},
            )
        }
    }

    /** 自动任务管理页 · 空规则集兜底态（无任务 → 空态 + 新建入口）。 */
    @Test
    fun autoTaskEmpty() {
        paparazzi.snapshot {
            AutoTaskScreen(
                state = AutoTaskListState(loading = false, rules = emptyList()),
                visibleRules = emptyList(),
                onBack = {},
                onQueryChange = {},
                onToggleSelect = {},
                onSelectAll = {},
                onRevert = {},
                onToggleEnabled = { _, _ -> },
                onEdit = {},
                onDebug = {},
                onShowLog = {},
                onRequestDelete = {},
                onDismissConfirm = {},
                onExecuteDelete = {},
                onDeleteSelection = {},
                onEnableSelection = {},
                onDisableSelection = {},
                onBatchCron = {},
                onOpenBatchCron = {},
                onCloseBatchCron = {},
                onExportSelection = {},
                onExportAll = {},
                onMove = { _, _ -> },
                onAdd = {},
                onImportLocal = {},
                onOpenImportOnline = {},
                onCloseImportUrl = {},
                onImportOnline = {},
                onHelp = {},
                onRetry = {},
                onDismissHelp = {},
                onClearLog = {},
                onDismissLog = {},
            )
        }
    }

    /** 本地导入页 · 空目录兜底态（无文件列表，空态文案 + 路径面包屑）。 */
    @Test
    fun importBookEmpty() {
        paparazzi.snapshot {
            ImportBookInkScreen(
                docs = emptyList(),
                selected = emptySet(),
                selectionTick = 0,
                docsTick = 0,
                sortTick = 0,
                pathText = "",
                canPop = false,
                scanning = false,
                rootMissing = false,
                sort = 0,
                query = "",
                labels = ImportBookInkLabels(
                    title = "导入本地书籍",
                    searchHint = "搜索书名",
                    emptyMessage = "当前目录为空",
                    emptyDir = "未选择目录",
                    scanningText = "扫描中…",
                    addToBookshelf = "加入书架",
                    goBack = "返回上级",
                    selectFolder = "选目录",
                    scanFolder = "扫描",
                    sortName = "按名称",
                    sortSize = "按大小",
                    sortTime = "按时间",
                    fileNameRule = "文件名规则",
                    savePath = "保存路径",
                    delete = "删除",
                    revert = "还原选择",
                    selectAll = "全选",
                    shelfBadge = "已在架",
                ),
                onQueryChange = {},
                onBack = {},
                onPopDir = {},
                onPickFolder = {},
                onScanFolder = {},
                onSort = {},
                onFileNameRule = {},
                onSavePath = {},
                onRowClick = {},
                onSelectAll = {},
                onRevertSelection = {},
                onDeleteSelection = {},
                onAddToBookshelf = {},
            )
        }
    }

    /** 书详情页 · 有内容态（书名 / 作者 / 元信息 / 简介区就位，封面走首字兜底）。 */
    @Test
    fun bookInfoContent() {
        paparazzi.snapshot {
            BookInfoInkScreen(
                ui = BookInfoInkUi(
                    name = "洛神赋",
                    author = "曹植",
                    origin = "洛水之滨",
                    lasted = "第 12 章",
                    tocLine = "共 48 章",
                    groupText = "未分组",
                    kinds = emptyList(),
                    introPresent = true,
                    introCanCollapse = false,
                    introExpanded = false,
                    chaptersEmpty = false,
                    bookMissing = false,
                    loading = false,
                    inShelf = false,
                    isLocal = false,
                    isWebFile = false,
                    sourceExists = true,
                    hasLogin = false,
                    canUpdateTask = false,
                    isLocalTxt = false,
                    hasCustomBtn = false,
                    canUpdateChecked = false,
                    splitLongChecked = false,
                    deleteAlertChecked = false,
                    coverBook = null,
                ),
                labels = BookInfoInkLabels(
                    title = "书籍详情",
                    author = "作者",
                    origin = "来源",
                    latest = "最新",
                    group = "分组",
                    toc = "目录",
                    changeSource = "换源",
                    changeGroup = "分组",
                    viewToc = "目录",
                    reading = "开始阅读",
                    shelfAdd = "加入书架",
                    shelfRemove = "移出书架",
                    introExpand = "展开简介",
                    introCollapse = "收起简介",
                    introEmpty = "暂无简介",
                    bookMissing = "书籍不存在",
                    bookNameFallback = "书",
                    customBtn = "自定义",
                    edit = "编辑",
                    share = "分享",
                    upload = "上传",
                    refresh = "刷新",
                    updateTask = "更新任务",
                    login = "登录",
                    toTop = "置顶",
                    sourceVariable = "源变量",
                    bookVariable = "书变量",
                    copyBookUrl = "复制书源",
                    copyTocUrl = "复制目录",
                    allowUpdate = "允许更新",
                    splitLongChapter = "拆分长章",
                    deleteAlert = "删除提示",
                    clearCache = "清缓存",
                    log = "日志",
                ),
                introHost = {},
                onBack = {},
                onCoverClick = {},
                onCoverLongClick = {},
                onNameClick = {},
                onNameLongClick = {},
                onAuthorClick = {},
                onAuthorLongClick = {},
                onOriginClick = {},
                onChangeSource = {},
                onViewToc = {},
                onChangeGroup = {},
                onKindClick = {},
                onToggleIntro = {},
                onRead = {},
                onToggleShelf = {},
                onRefresh = {},
                onMenuCustomBtn = {},
                onMenuEdit = {},
                onMenuShare = {},
                onMenuUpload = {},
                onMenuUpdateTask = {},
                onMenuLogin = {},
                onMenuTop = {},
                onMenuSourceVariable = {},
                onMenuBookVariable = {},
                onMenuCopyBookUrl = {},
                onMenuCopyTocUrl = {},
                onMenuCanUpdate = {},
                onMenuSplitLongChapter = {},
                onMenuDeleteAlert = {},
                onMenuClearCache = {},
                onMenuLog = {},
            )
        }
    }

    /** 书详情页 · 书缺失兜底态（条目已不在库 / 源失效，落空态引导与刷新钮，不渲染主列与底栏）。 */
    @Test
    fun bookInfoMissing() {
        paparazzi.snapshot {
            BookInfoInkScreen(
                ui = BookInfoInkUi(
                    name = "广陵散轶卷",
                    author = "佚名",
                    origin = "",
                    lasted = "",
                    tocLine = "",
                    groupText = "",
                    kinds = emptyList(),
                    introPresent = false,
                    introCanCollapse = false,
                    introExpanded = false,
                    chaptersEmpty = true,
                    bookMissing = true,
                    loading = false,
                    inShelf = false,
                    isLocal = false,
                    isWebFile = false,
                    sourceExists = false,
                    hasLogin = false,
                    canUpdateTask = false,
                    isLocalTxt = false,
                    hasCustomBtn = false,
                    canUpdateChecked = false,
                    splitLongChecked = false,
                    deleteAlertChecked = false,
                    coverBook = null,
                ),
                labels = BookInfoInkLabels(
                    title = "书籍详情",
                    author = "作者",
                    origin = "来源",
                    latest = "最新",
                    group = "分组",
                    toc = "目录",
                    changeSource = "换源",
                    changeGroup = "分组",
                    viewToc = "目录",
                    reading = "开始阅读",
                    shelfAdd = "加入书架",
                    shelfRemove = "移出书架",
                    introExpand = "展开简介",
                    introCollapse = "收起简介",
                    introEmpty = "暂无简介",
                    bookMissing = "书籍不存在",
                    bookNameFallback = "书",
                    customBtn = "自定义",
                    edit = "编辑",
                    share = "分享",
                    upload = "上传",
                    refresh = "刷新",
                    updateTask = "更新任务",
                    login = "登录",
                    toTop = "置顶",
                    sourceVariable = "源变量",
                    bookVariable = "书变量",
                    copyBookUrl = "复制书源",
                    copyTocUrl = "复制目录",
                    allowUpdate = "允许更新",
                    splitLongChapter = "拆分长章",
                    deleteAlert = "删除提示",
                    clearCache = "清缓存",
                    log = "日志",
                ),
                introHost = {},
                onBack = {},
                onCoverClick = {},
                onCoverLongClick = {},
                onNameClick = {},
                onNameLongClick = {},
                onAuthorClick = {},
                onAuthorLongClick = {},
                onOriginClick = {},
                onChangeSource = {},
                onViewToc = {},
                onChangeGroup = {},
                onKindClick = {},
                onToggleIntro = {},
                onRead = {},
                onToggleShelf = {},
                onRefresh = {},
                onMenuCustomBtn = {},
                onMenuEdit = {},
                onMenuShare = {},
                onMenuUpload = {},
                onMenuUpdateTask = {},
                onMenuLogin = {},
                onMenuTop = {},
                onMenuSourceVariable = {},
                onMenuBookVariable = {},
                onMenuCopyBookUrl = {},
                onMenuCopyTocUrl = {},
                onMenuCanUpdate = {},
                onMenuSplitLongChapter = {},
                onMenuDeleteAlert = {},
                onMenuClearCache = {},
                onMenuLog = {},
            )
        }
    }

    /** 词典规则页 · 空规则集兜底态。 */
    @Test
    fun dictRuleEmpty() {
        paparazzi.snapshot {
            DictRuleScreen(
                state = DictRuleListState(loading = false, rules = emptyList()),
                onBack = {},
                onToggleSelect = {},
                onSelectAll = {},
                onRevert = {},
                onToggleEnabled = {},
                onEdit = {},
                onRequestDelete = {},
                onDismissConfirm = {},
                onExecuteDelete = {},
                onDeleteSelection = {},
                onEnableSelection = {},
                onDisableSelection = {},
                onShareSelection = {},
                onExportSelection = {},
                onMove = { _, _ -> },
                onAdd = {},
                onImportLocal = {},
                onImportOnline = {},
                onImportQr = {},
                onImportDefault = {},
                onHelp = {},
                onRetry = {},
                onSaveEdit = {},
                onDismissEdit = {},
                onCopyEdit = {},
                onPasteEdit = {},
                onDismissHelp = {},
            )
        }
    }

    /** 本机文件浏览页 · 空目录兜底态。 */
    @Test
    fun fileManageEmpty() {
        paparazzi.snapshot {
            FileManageScreen(
                state = FileManageState(),
                visibleFiles = emptyList(),
                onBack = {},
                onQueryChange = {},
                onOpenDir = {},
                onOpenFile = {},
                onPop = {},
                onRetry = {},
                onJump = {},
                onRequestDelete = {},
                onDismissConfirm = {},
                onExecuteDelete = {},
            )
        }
    }

    /** 高亮规则页 · 空规则集兜底态。 */
    @Test
    fun highlightRuleEmpty() {
        paparazzi.snapshot {
            HighlightRuleScreen(
                rules = emptyList(),
                selection = emptyList(),
                onBack = {},
                onAdd = {},
                onImportLocal = {},
                onExportAll = {},
                onGroupManage = {},
                onGroupFilter = {},
                onToggleSelect = { _, _ -> },
                onSelectAll = {},
                onRevertSelection = {},
                onSwitch = { _, _ -> },
                onEdit = {},
                onTop = {},
                onBottom = {},
                onDelete = {},
                onEnableSelection = {},
                onDisableSelection = {},
                onTopSelection = {},
                onBottomSelection = {},
                onExportSelection = {},
                onShareSelection = {},
                onDeleteSelection = {},
            )
        }
    }

    /** 纪年页 · 世系缺失兜底态（无史料行，干支与兜底文案保留，不空白）。 */
    @Test
    fun chronoMissingRows() {
        paparazzi.snapshot {
            ChronoScreen(
                state = ChronoViewState(
                    year = null,
                    yearLabel = "年代未载",
                    ganzhi = "—",
                    agoText = "",
                    dayGanzhi = "—",
                    rows = emptyList(),
                    rowsMissing = true,
                ),
                onShiftYear = {},
            )
        }
    }
}
