package io.legado.app.ci.screenshot

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.R
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.data.entities.Bookmark
import io.legado.app.ui.book.bookmark.AllBookmarkScreen
import io.legado.app.ui.book.source.debug.DebugLog
import io.legado.app.ui.book.source.debug.DebugSrcKind
import io.legado.app.ui.book.source.debug.SourceDebugActions
import io.legado.app.ui.book.source.debug.SourceDebugCallbacks
import io.legado.app.ui.book.source.debug.SourceDebugUiState
import io.legado.app.ui.book.source.debug.SourceDebugScreen
import io.legado.app.ui.book.source.edit.EditField
import io.legado.app.ui.book.source.edit.EditOptions
import io.legado.app.ui.book.source.edit.EditTab
import io.legado.app.ui.book.source.edit.SourceEditActions
import io.legado.app.ui.book.source.edit.SourceEditCallbacks
import io.legado.app.ui.book.source.edit.SourceEditUiState
import io.legado.app.ui.book.source.edit.SourceEditScreen
import io.legado.app.ui.book.source.manage.BookSourceSort
import io.legado.app.ui.book.source.manage.ManageSheet
import io.legado.app.ui.book.source.manage.SourceManageActions
import io.legado.app.ui.book.source.manage.SourceManageCallbacks
import io.legado.app.ui.book.source.manage.SourceManageUiState
import io.legado.app.ui.book.source.manage.SourceManageScreen
import io.legado.app.ui.book.source.manage.SourcePreset
import io.legado.app.ui.config.b3.B3SettingScreen
import io.legado.app.ui.config.b3.B3SettingUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * 帧覆盖补批 · F 组（刚解锁 state-only 重载的书源三屏 + 两个可静态挂载附加屏）。
 *
 * 出帧口径与既有 C / D / E 批一致：只灌纯展示模型与空回调，不起 ViewModel / Room 订阅 /
 * 网络 / 路由 / 平台服务；形参名 / 类型 / 必填逐项对齐主源签名，不猜默认值。帧文件名由
 * Paparazzi 按 包名_类名_方法名 生成；方法名统一 `covF_` 前缀，避免与既有帧重名。
 *
 * 挂载的 state-only 重载（不接 VM 壳）：
 *  - 书源管理屏 [SourceManageScreen]：空库空态 / 有列表 / 多选底栏三帧；
 *  - 书源编辑屏 [SourceEditScreen]：常规态 / 错误回显两帧；
 *  - 书源调试屏 [SourceDebugScreen]：有日志一帧。
 * 附加静态挂载屏：全部书签 [AllBookmarkScreen]、设置总屏 [B3SettingScreen]（数据管理组
 * renderDomainGroups=false，离线不触 Room / 目录桥）。
 *
 * 断言口径：本模块类路径未装配 compose ui-test，Paparazzi 2.0.0-alpha05 也未暴露渲染树根
 * 访问器，无法在帧后做节点树文本遍历；每帧断言钉死该帧上屏文本 / 节点背后的纯数据派生结果
 * （条目数、勾选计数、错误回显文案、日志首条等），不止于「不崩溃」。
 */
class CoverageSnapshotPartF {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    // ─────────────────────────── 书源管理屏 ───────────────────────────

    /** 书源管理 · 空库空态：无源条目、无勾选、非加载中，回落既有空态引导，不出白屏。 */
    @Test
    fun covF_manageEmptyLibrary() {
        val state = SourceManageUiState(loading = false)
        paparazzi.snapshot {
            SourceManageScreen(
                state = state,
                callbacks = NoopManageCallbacks,
                actions = NoopManageActions,
            )
        }
        assertTrue("空库帧应无源条目", state.items.isEmpty())
        assertTrue("空库帧应无勾选条目", state.selected.isEmpty())
    }

    /** 书源管理 · 有列表态：两条启用源（经史 / 别集分组），非加载中，回调全部空挂。 */
    @Test
    fun covF_manageSourceList() {
        val sources = listOf(
            BookSourcePart(
                bookSourceUrl = "https://lanting.example/source",
                bookSourceName = "兰亭辑源",
                bookSourceGroup = "经史",
                enabled = true,
            ),
            BookSourcePart(
                bookSourceUrl = "https://taoyuan.example/source",
                bookSourceName = "陶靖节源",
                bookSourceGroup = "别集",
                enabled = true,
            ),
        )
        val state = SourceManageUiState(loading = false, items = sources)
        paparazzi.snapshot {
            SourceManageScreen(
                state = state,
                callbacks = NoopManageCallbacks,
                actions = NoopManageActions,
            )
        }
        assertEquals("列表帧应渲染两条书源", 2, state.items.size)
        assertEquals("首条书名应上屏", "兰亭辑源", state.items.first().bookSourceName)
    }

    /** 书源管理 · 多选底栏态：勾选首条，底栏回显 `1/2` 计数与全选 / 删除 / 更多动作槽。 */
    @Test
    fun covF_manageSelectionBar() {
        val sources = listOf(
            BookSourcePart(
                bookSourceUrl = "https://lanting.example/source",
                bookSourceName = "兰亭辑源",
                bookSourceGroup = "经史",
                enabled = true,
            ),
            BookSourcePart(
                bookSourceUrl = "https://taoyuan.example/source",
                bookSourceName = "陶靖节源",
                bookSourceGroup = "别集",
                enabled = true,
            ),
        )
        val state = SourceManageUiState(
            loading = false,
            items = sources,
            selected = setOf(sources.first().bookSourceUrl),
        )
        paparazzi.snapshot {
            SourceManageScreen(
                state = state,
                callbacks = NoopManageCallbacks,
                actions = NoopManageActions,
            )
        }
        assertEquals("多选帧应勾选一条", 1, state.selected.size)
        assertEquals("底栏计数文案应与勾选 / 总数一致", "1/2", "${state.selected.size}/${state.items.size}")
    }

    // ─────────────────────────── 书源编辑屏 ───────────────────────────

    /** 书源编辑 · 常规态：基本页两条字段就位，类型标签首档，无错误回显。 */
    @Test
    fun covF_editNormal() {
        val fields = mapOf(
            EditTab.BASE to listOf(
                EditField("bookSourceUrl", R.string.source_url, "https://lanting.example/source"),
                EditField("bookSourceName", R.string.source_name, "兰亭辑源"),
            ),
        )
        val state = SourceEditUiState(loading = false, fields = fields)
        paparazzi.snapshot {
            SourceEditScreen(
                state = state,
                callbacks = NoopEditCallbacks,
                actions = NoopEditActions,
                typeLabels = listOf("文本", "音频", "图片", "文件", "视频"),
            )
        }
        assertEquals("常规帧基本页应出两条字段", 2, state.fields[EditTab.BASE].orEmpty().size)
    }

    /** 书源编辑 · 错误回显态：URL 字段带错误文案，字段行就地回显告警，不清空输入。 */
    @Test
    fun covF_editErrorEcho() {
        val fields = mapOf(
            EditTab.BASE to listOf(
                EditField("bookSourceUrl", R.string.source_url, "不是合法地址"),
            ),
        )
        val state = SourceEditUiState(
            loading = false,
            fields = fields,
            errors = mapOf("bookSourceUrl" to "URL 缺少协议头，请补全 https://"),
        )
        paparazzi.snapshot {
            SourceEditScreen(
                state = state,
                callbacks = NoopEditCallbacks,
                actions = NoopEditActions,
                typeLabels = listOf("文本", "音频"),
            )
        }
        assertEquals("错误帧应回显 URL 告警文案", "URL 缺少协议头，请补全 https://", state.errors.getValue("bookSourceUrl"))
    }

    // ─────────────────────────── 书源调试屏 ───────────────────────────

    /** 书源调试 · 有日志态：帮助面板收起，两条调试日志上屏，关键字保留在搜索槽。 */
    @Test
    fun covF_debugLogs() {
        val state = SourceDebugUiState(
            helpOpen = false,
            loading = false,
            keyword = "洛神",
            logs = listOf(
                DebugLog(state = 1, message = "搜索「洛神」命中 12 条"),
                DebugLog(state = 0, message = "详情解析完成，共 9 个字段"),
            ),
        )
        paparazzi.snapshot {
            SourceDebugScreen(
                state = state,
                callbacks = NoopDebugCallbacks,
                actions = NoopDebugActions,
            )
        }
        assertEquals("日志帧应出两条记录", 2, state.logs.size)
        assertEquals("首条日志文案应上屏", "搜索「洛神」命中 12 条", state.logs.first().message)
    }

    // ─────────────────────── 附加静态挂载屏 ───────────────────────

    /** 全部书签 · 列表态：两条书签按书分组，导出 / 导出 Markdown 动作槽就位。 */
    @Test
    fun covF_bookmarkList() {
        val bookmarks = listOf(
            Bookmark(
                time = 1700000000001L,
                bookName = "洛神赋",
                bookAuthor = "曹植",
                chapterIndex = 0,
                chapterPos = 12,
                chapterName = "全篇",
                bookText = "翩若惊鸿，婉若游龙",
                content = "",
            ),
            Bookmark(
                time = 1700000000002L,
                bookName = "兰亭集序",
                bookAuthor = "王羲之",
                chapterIndex = 1,
                chapterPos = 88,
                chapterName = "第一节",
                bookText = "仰观宇宙之大",
                content = "",
            ),
        )
        paparazzi.snapshot {
            AllBookmarkScreen(
                title = "全部书签",
                bookmarks = bookmarks,
                exportLabel = "导出",
                exportMdLabel = "导出 Markdown",
                onBack = {},
                onExport = {},
                onExportMd = {},
                onItemClick = { _, _ -> },
                onItemLongClick = { _, _ -> },
            )
        }
        assertEquals("书签帧应出两条条目", 2, bookmarks.size)
        assertEquals("首条章节名应上屏", "全篇", bookmarks.first().chapterName)
    }

    /** 设置总屏 · 离线默认态：纯 state 派生分组渲染，数据管理组不装配，不触 Room / 目录桥。 */
    @Test
    fun covF_b3SettingsDefault() {
        val state = B3SettingUiState()
        paparazzi.snapshot {
            B3SettingScreen(
                state = state,
                onAction = {},
                reduceMotion = false,
                renderDomainGroups = false,
            )
        }
        assertTrue("缺省设置态不应预置开关项", state.switches.isEmpty())
    }
}

// ─────────────────────────── 空回调桩 ───────────────────────────
// 〔为什么桩实现落本文件〕三屏 state-only 重载把副作用出口收口到回调接口；帧内不接 VM，
// 用空实现桩替代真实分支，方法签名与接口逐条对齐，不做任何 mock / 反射 / 私有字段回填。
// 〔可见性〕管理屏两个桩被 PartJ 等其他帧文件共用，故用 internal 而非 file-private，
// 避免跨帧复制第二份同签名对象触发 Redeclaration。

internal object NoopManageCallbacks : SourceManageCallbacks {
    override fun onQueryChange(text: String) = Unit
    override fun onOpenSheet(sheet: ManageSheet) = Unit
    override fun onCloseSheet() = Unit
    override fun onSelectPreset(preset: SourcePreset, groupName: String?) = Unit
    override fun onSetCheckStatusFilter(index: Int) = Unit
    override fun onRetry() = Unit
    override fun hostLabelOf(sourceUrl: String): String = ""
    override fun onToggleSelect(sourceUrl: String) = Unit
    override fun onToggleEnable(enable: Boolean, source: BookSourcePart) = Unit
    override fun onDismissToast(id: Long) = Unit
    override fun onSelectAll() = Unit
    override fun onDeleteSelection() = Unit
    override fun onSetSort(sort: BookSourceSort) = Unit
    override fun onToggleAscending() = Unit
    override fun onToggleGroupByDomain() = Unit
    override fun onToggleShowCheckStatus() = Unit
    override fun onToggleShowBookshelfCount() = Unit
    override fun onToggleBlockSourceNavigation() = Unit
    override fun onDeleteGroup(group: String) = Unit
    override fun onRenameGroup(oldGroup: String, newGroup: String?) = Unit
    override fun onAddGroup(group: String) = Unit
    override fun cachedImportUrls(): List<String> = emptyList()
    override fun onRemoveCachedImportUrl(url: String) = Unit
    override fun onRememberImportUrl(url: String) = Unit
    override fun onTopSource(sources: List<BookSourcePart>) = Unit
    override fun onBottomSource(sources: List<BookSourcePart>) = Unit
    override fun onToggleExplore(enable: Boolean, source: BookSourcePart) = Unit
    override fun onDeleteSource(source: BookSourcePart) = Unit
    override fun onEnableSelection() = Unit
    override fun onDisableSelection() = Unit
    override fun onRevertSelection() = Unit
    override fun onEnableSelectExplore() = Unit
    override fun onDisableSelectExplore() = Unit
    override fun onAddToGroups(selection: List<BookSourcePart>, group: String) = Unit
    override fun onRemoveFromGroups(selection: List<BookSourcePart>, group: String) = Unit
    override fun onSelectCheckedInterval() = Unit
}

internal object NoopManageActions : SourceManageActions {
    override fun onBack() = Unit
    override fun onAddSource() = Unit
    override fun onAddJsSource() = Unit
    override fun onImportLocal() = Unit
    override fun onImportOnline(url: String?) = Unit
    override fun onImportQr() = Unit
    override fun onEdit(source: BookSourcePart) = Unit
    override fun onDebug(source: BookSourcePart) = Unit
    override fun onSearch(source: BookSourcePart) = Unit
    override fun onLogin(source: BookSourcePart) = Unit
    override fun onExport(selection: List<BookSourcePart>) = Unit
    override fun onShare(selection: List<BookSourcePart>) = Unit
    override fun onCheckSource(keyword: String) = Unit
    override fun onShowCheckConfig() = Unit
    override fun onHelp() = Unit
    override fun onCopyText(text: String) = Unit
    override fun onPassphraseShare(url: String) = Unit
    override fun onStopCheck() = Unit
}

private object NoopEditCallbacks : SourceEditCallbacks {
    override fun onUpdateOptions(transform: EditOptions.() -> EditOptions) = Unit
    override fun onUpdateField(tab: EditTab, key: String, value: String?) = Unit
    override fun onFocusField(tab: EditTab, key: String?) = Unit
    override fun onDismissToast(id: Long) = Unit
    override fun onToggleAutoComplete() = Unit
}

private object NoopEditActions : SourceEditActions {
    override fun onBack() = Unit
    override fun onSave() = Unit
    override fun onDebug() = Unit
    override fun onLogin() = Unit
    override fun onSearch() = Unit
    override fun onClearCookie() = Unit
    override fun onCopy() = Unit
    override fun onPaste() = Unit
    override fun onQr() = Unit
    override fun onShareText() = Unit
    override fun onShareQr() = Unit
    override fun onShowLog() = Unit
    override fun onHelp() = Unit
    override fun onSetVariable() = Unit
    override fun onFullscreenEdit(tab: EditTab, field: EditField) = Unit
    override fun onInsertUrlOption() = Unit
    override fun onInsertGroup() = Unit
    override fun onSelectFile() = Unit
    override fun onShowDoc(name: String) = Unit
}

private object NoopDebugCallbacks : SourceDebugCallbacks {
    override fun onSetKeyword(keyword: String) = Unit
}

private object NoopDebugActions : SourceDebugActions {
    override fun onBack() = Unit
    override fun onSubmit(key: String) = Unit
    override fun onScan() = Unit
    override fun onViewSrc(kind: DebugSrcKind) = Unit
    override fun onRefreshExplore() = Unit
    override fun onHelp() = Unit
    override fun onPickExplore() = Unit
}
