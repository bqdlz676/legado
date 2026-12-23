package io.legado.app.ui.book.source.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.InkLoadingDots
import io.legado.app.ui.components.InkToastHost
import io.legado.app.ui.components.ToolGlyphButton

/**
 * 落文 · 书源管理页宿主动作（Activity 实现；纯 UI 不直接碰契约 / Fragment / 文件选择器）。
 */
interface SourceManageActions {
    fun onBack()
    fun onAddSource()
    fun onAddJsSource()
    fun onImportLocal()
    fun onImportOnline(url: String?)
    fun onImportQr()
    fun onEdit(source: BookSourcePart)
    fun onDebug(source: BookSourcePart)
    fun onSearch(source: BookSourcePart)
    fun onLogin(source: BookSourcePart)
    fun onExport(selection: List<BookSourcePart>)
    fun onShare(selection: List<BookSourcePart>)
    fun onCheckSource(keyword: String)
    fun onShowCheckConfig()
    fun onHelp()
    fun onCopyText(text: String)
    fun onPassphraseShare(url: String)
    fun onStopCheck()
}

/**
 * 落文 · 书源管理屏 state-only 回调契约。
 *
 * 〔为什么拆出来〕纯数据 [SourceManageUiState] 之外的全部副作用出口统一收口到本接口：
 * VM 壳逐方法委托；Paparazzi / JVM 单测可传桩实现直接出帧，不再构造需要 Application、
 * Room DAO 与 AppConfig 回填的 [SourceManageViewModel]。每个成员与旧 VM 方法一一对应，
 * 语义、入参与触发时机逐条不变，本接口不新增页面行为。
 */
interface SourceManageCallbacks {
    /** 搜索框原文变更（旧 vm.onQueryChange） */
    fun onQueryChange(text: String)
    /** 打开半屏 Sheet（旧 vm.openSheet） */
    fun onOpenSheet(sheet: ManageSheet)
    /** 关闭当前半屏 Sheet（旧 vm.closeSheet） */
    fun onCloseSheet()
    /** 预设筛选切换（旧 vm.selectPreset） */
    fun onSelectPreset(preset: SourcePreset, groupName: String?)
    /** 校验状态筛选项下标切换（旧 vm.setCheckStatusFilter） */
    fun onSetCheckStatusFilter(index: Int)
    /** 失败重试（旧 vm.retry） */
    fun onRetry()
    /** 取书源域名分组标题（旧 vm.getSourceHost；内部带 hostMap 备忘） */
    fun hostLabelOf(sourceUrl: String): String
    /** 勾选 / 取消勾选一条（旧 vm.toggleSelect） */
    fun onToggleSelect(sourceUrl: String)
    /** 启停一条书源（旧 vm.enable） */
    fun onToggleEnable(enable: Boolean, source: BookSourcePart)
    /** 收起轻提示（旧 vm.dismissToast） */
    fun onDismissToast(id: Long)
    /** 全选当前可见源（旧 vm.selectAll） */
    fun onSelectAll()
    /** 批量删除当前选中并清空选择（旧 vm.delete + vm.clearSelection） */
    fun onDeleteSelection()
    /** 排序维度切换（旧 vm.setSort） */
    fun onSetSort(sort: BookSourceSort)
    /** 升降序翻转（旧 vm.toggleAscending） */
    fun onToggleAscending()
    /** 域名归组开关（旧 vm.toggleGroupByDomain） */
    fun onToggleGroupByDomain()
    /** 校验状态可见开关（旧 vm.toggleShowCheckStatus） */
    fun onToggleShowCheckStatus()
    /** 书架引用数可见开关（旧 vm.toggleShowBookshelfCount） */
    fun onToggleShowBookshelfCount()
    /** 拦截书源跳转开关（旧 vm.toggleBlockSourceNavigation） */
    fun onToggleBlockSourceNavigation()
    /** 删分组（旧 vm.deleteGroup） */
    fun onDeleteGroup(group: String)
    /** 重命名分组（旧 vm.renameGroup） */
    fun onRenameGroup(oldGroup: String, newGroup: String?)
    /** 新建分组并归入未分组源（旧 vm.addGroup） */
    fun onAddGroup(group: String)
    /** 在线导入历史地址（旧 vm.cachedImportUrls） */
    fun cachedImportUrls(): List<String>
    /** 移除一条在线导入历史（旧 vm.removeCachedImportUrl） */
    fun onRemoveCachedImportUrl(url: String)
    /** 记录一条在线导入历史（旧 vm.rememberImportUrl） */
    fun onRememberImportUrl(url: String)
    /** 置顶（旧 vm.topSource） */
    fun onTopSource(sources: List<BookSourcePart>)
    /** 置底（旧 vm.bottomSource） */
    fun onBottomSource(sources: List<BookSourcePart>)
    /** 发现开关切换（旧 vm.enableExplore） */
    fun onToggleExplore(enable: Boolean, source: BookSourcePart)
    /** 删除单条（旧 vm.delete） */
    fun onDeleteSource(source: BookSourcePart)
    /** 批量启用（旧 vm.enableSelection） */
    fun onEnableSelection()
    /** 批量禁用（旧 vm.disableSelection） */
    fun onDisableSelection()
    /** 反选（旧 vm.revertSelection） */
    fun onRevertSelection()
    /** 批量启用发现（旧 vm.enableSelectExplore） */
    fun onEnableSelectExplore()
    /** 批量禁用发现（旧 vm.disableSelectExplore） */
    fun onDisableSelectExplore()
    /** 加入分组（旧 vm.selectionAddToGroups） */
    fun onAddToGroups(selection: List<BookSourcePart>, group: String)
    /** 移出分组（旧 vm.selectionRemoveFromGroups） */
    fun onRemoveFromGroups(selection: List<BookSourcePart>, group: String)
    /** 选中区间全选（旧 vm.selectCheckedInterval） */
    fun onSelectCheckedInterval()
}

/**
 * 落文 · 书源管理页（绢帛纸底 + 暖金描边卡片；替代旧 BookSourceActivity + BookSourceAdapter + 全部旧菜单）。
 *
 * 覆盖旧页全部功能：搜索 / 预设筛选 / 分组筛选 / 七种排序 + 升降序 / 域名归组 / 多选 /
 * 批量启停 / 批量发现 / 批量分组 / 置顶置底 / 导出 / 分享 / 校验 / 书架引用数 / 校验状态。
 * 边界兜底：空库、无匹配、加载中、失败重试、离线缓存全部有明确文案与可重试路径。
 * 颜色一律取既有 token，不内联 hex；空 / 无果 / 不可用三档走 [InkEmptyState]。
 *
 * 本重载为 state-only 槽：只吃纯数据 [state] 与 [callbacks] 副作用出口，不持有 ViewModel；
 * 帧覆盖 / 单测可直接构造出帧。VM 绑定由同名 [SourceManageScreen] 壳重载完成。
 */
@Composable
fun SourceManageScreen(
    state: SourceManageUiState,
    callbacks: SourceManageCallbacks,
    actions: SourceManageActions,
    modifier: Modifier = Modifier,
) {
    var searchActive by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage),
    ) {
        Column(Modifier.fillMaxSize()) {
            HeaderBar(
                state = state,
                searchActive = searchActive,
                onSearchToggle = { searchActive = !searchActive },
                onQueryChange = callbacks::onQueryChange,
                onBack = actions::onBack,
                onAdd = actions::onAddSource,
                onOverflow = { callbacks.onOpenSheet(ManageSheet.MainOptions) },
            )

            PresetChips(state = state, onSelect = callbacks::onSelectPreset)

            if (state.showCheckStatus) {
                CheckStatusChips(state = state, onSelect = callbacks::onSetCheckStatusFilter)
            }

            if (state.checking) {
                CheckBanner(message = state.checkMessage, onCancel = actions::onStopCheck)
            }

            // 离线但本地缓存条目仍在：列表顶部出通栏轻提示条；条身不挂点击 / 长按，行点击与长按入口照常可用。
            if (state.showOfflineBanner) {
                OfflineCacheBanner()
            }

            Box(Modifier.weight(1f)) {
                when {
                    state.loading -> LoadingBody()
                    // 无源兜底：列表为空一律落既有 [InkEmptyState] 三档（错误重试 / 无果文案 / 空库引导），不白屏。
                    state.items.isEmpty() -> EmptyBody(
                        state = state,
                        onAdd = actions::onAddSource,
                        onRetry = callbacks::onRetry,
                    )
                    else -> SourceList(
                        state = state,
                        callbacks = callbacks,
                        actions = actions,
                    )
                }
            }

            if (state.inSelectionMode) {
                SelectionBar(state = state, callbacks = callbacks, actions = actions)
            }
        }

        InkToastHost(
            toasts = state.toasts,
            modifier = Modifier.align(Alignment.BottomCenter),
            onDismiss = { callbacks.onDismissToast(it.id) },
        )

        ManageSheets(state = state, callbacks = callbacks, actions = actions)
    }
}

/**
 * VM 绑定壳：从 [vm] 取数后转成纯数据委托给 state-only 重载；
 * 点击语义、列表顺序、空态文案与旧屏逐条不变。本重载只做方法委托，不新增页面逻辑。
 */
@Composable
fun SourceManageScreen(
    state: SourceManageUiState,
    vm: SourceManageViewModel,
    actions: SourceManageActions,
    modifier: Modifier = Modifier,
) {
    SourceManageScreen(
        state = state,
        callbacks = object : SourceManageCallbacks {
            override fun onQueryChange(text: String) = vm.onQueryChange(text)
            override fun onOpenSheet(sheet: ManageSheet) = vm.openSheet(sheet)
            override fun onCloseSheet() = vm.closeSheet()
            override fun onSelectPreset(preset: SourcePreset, groupName: String?) =
                vm.selectPreset(preset, groupName)
            override fun onSetCheckStatusFilter(index: Int) = vm.setCheckStatusFilter(index)
            override fun onRetry() = vm.retry()
            override fun hostLabelOf(sourceUrl: String) = vm.getSourceHost(sourceUrl)
            override fun onToggleSelect(sourceUrl: String) = vm.toggleSelect(sourceUrl)
            override fun onToggleEnable(enable: Boolean, source: BookSourcePart) =
                vm.enable(enable, source)
            override fun onDismissToast(id: Long) = vm.dismissToast(id)
            override fun onSelectAll() = vm.selectAll()
            override fun onDeleteSelection() {
                vm.delete(state.selection)
                vm.clearSelection()
            }
            override fun onSetSort(sort: BookSourceSort) = vm.setSort(sort)
            override fun onToggleAscending() = vm.toggleAscending()
            override fun onToggleGroupByDomain() = vm.toggleGroupByDomain()
            override fun onToggleShowCheckStatus() = vm.toggleShowCheckStatus()
            override fun onToggleShowBookshelfCount() = vm.toggleShowBookshelfCount()
            override fun onToggleBlockSourceNavigation() = vm.toggleBlockSourceNavigation()
            override fun onDeleteGroup(group: String) = vm.deleteGroup(group)
            override fun onRenameGroup(oldGroup: String, newGroup: String?) =
                vm.renameGroup(oldGroup, newGroup)
            override fun onAddGroup(group: String) = vm.addGroup(group)
            override fun cachedImportUrls(): List<String> = vm.cachedImportUrls()
            override fun onRemoveCachedImportUrl(url: String) = vm.removeCachedImportUrl(url)
            override fun onRememberImportUrl(url: String) = vm.rememberImportUrl(url)
            override fun onTopSource(sources: List<BookSourcePart>) = vm.topSource(sources)
            override fun onBottomSource(sources: List<BookSourcePart>) = vm.bottomSource(sources)
            override fun onToggleExplore(enable: Boolean, source: BookSourcePart) =
                vm.enableExplore(enable, source)
            override fun onDeleteSource(source: BookSourcePart) = vm.delete(listOf(source))
            override fun onEnableSelection() { vm.enableSelection() }
            override fun onDisableSelection() { vm.disableSelection() }
            override fun onRevertSelection() { vm.revertSelection() }
            override fun onEnableSelectExplore() { vm.enableSelectExplore() }
            override fun onDisableSelectExplore() { vm.disableSelectExplore() }
            override fun onAddToGroups(selection: List<BookSourcePart>, group: String) =
                vm.selectionAddToGroups(selection, group)
            override fun onRemoveFromGroups(selection: List<BookSourcePart>, group: String) =
                vm.selectionRemoveFromGroups(selection, group)
            override fun onSelectCheckedInterval() = vm.selectCheckedInterval()
        },
        actions = actions,
        modifier = modifier,
    )
}

// ───────────────────────────── 顶栏 ─────────────────────────────

@Composable
private fun HeaderBar(
    state: SourceManageUiState,
    searchActive: Boolean,
    onSearchToggle: () -> Unit,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onOverflow: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ToolGlyphButton(
                label = "",
                icon = R.drawable.ic_arrow_back,
                contentDescription = stringResource(R.string.back),
                onClick = onBack,
            )
            Spacer(Modifier.width(ComponentTokens.spaceXs))
            androidx.compose.foundation.text.BasicText(
                text = stringResource(R.string.book_source_manage_title),
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 19.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                    fontWeight = FontWeight.SemiBold,
                ),
                modifier = Modifier.weight(1f),
            )
            ToolGlyphButton(
                label = "",
                icon = R.drawable.ic_search,
                contentDescription = stringResource(R.string.search),
                onClick = onSearchToggle,
            )
            ToolGlyphButton(
                label = "",
                icon = R.drawable.ic_add,
                contentDescription = stringResource(R.string.add),
                onClick = onAdd,
            )
            ToolGlyphButton(
                label = "",
                icon = R.drawable.ic_more,
                contentDescription = stringResource(R.string.menu),
                onClick = onOverflow,
            )
        }
        if (searchActive) {
            Spacer(Modifier.height(ComponentTokens.spaceSm))
            SearchField(query = state.query, onQueryChange = onQueryChange)
        }
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            cursorBrush = SolidColor(ComponentTokens.textAccent),
            textStyle = TextStyle(
                color = ComponentTokens.textPrimary,
                fontFamily = InkFonts.composeFamily,
                fontSize = 15.sp,
            ),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    androidx.compose.foundation.text.BasicText(
                        text = stringResource(R.string.search_book_source),
                        style = TextStyle(
                            color = ComponentTokens.textTertiary,
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 15.sp,
                        ),
                    )
                }
                inner()
            },
        )
    }
}

// ───────────────────────────── 筛选 chips ─────────────────────────────

@Composable
private fun PresetChips(state: SourceManageUiState, onSelect: (SourcePreset, String?) -> Unit) {
    val presets = listOf(
        SourcePreset.ALL to stringResource(R.string.source_filter_all),
        SourcePreset.ENABLED to stringResource(R.string.enabled),
        SourcePreset.DISABLED to stringResource(R.string.disabled),
        SourcePreset.LOGIN to stringResource(R.string.need_login),
        SourcePreset.NO_GROUP to stringResource(R.string.no_group),
        SourcePreset.EXPLORE_ENABLED to stringResource(R.string.enabled_explore),
        SourcePreset.EXPLORE_DISABLED to stringResource(R.string.disabled_explore),
    )
    ChipRow {
        presets.forEach { (preset, label) ->
            Chip(
                label = label,
                selected = state.preset == preset,
                onClick = { onSelect(preset, null) },
            )
        }
        state.groups.forEach { group ->
            Chip(
                label = group,
                selected = state.preset == SourcePreset.GROUP && state.groupName == group,
                onClick = { onSelect(SourcePreset.GROUP, group) },
            )
        }
    }
}

@Composable
private fun CheckStatusChips(state: SourceManageUiState, onSelect: (Int) -> Unit) {
    val labels = listOf(
        stringResource(R.string.source_filter_all),
        stringResource(R.string.source_check_needed),
        stringResource(R.string.source_check_passed),
        stringResource(R.string.source_check_failed),
        stringResource(R.string.source_check_uncheckable),
    )
    ChipRow {
        labels.forEachIndexed { index, label ->
            Chip(label = label, selected = state.checkStatusFilter == index, onClick = { onSelect(index) })
        }
    }
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
    ) { content() }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val gesture = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.chipRadius))
            .background(if (selected) ComponentTokens.colorGlow else ComponentTokens.bgSurface)
            .border(
                1.dp,
                if (selected) ComponentTokens.brandGold else ComponentTokens.colorDivider,
                RoundedCornerShape(ComponentTokens.chipRadius),
            )
            .clickable(
                interactionSource = gesture,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = ComponentTokens.spaceSm, vertical = 8.dp),
    ) {
        androidx.compose.foundation.text.BasicText(
            text = label,
            style = TextStyle(
                color = if (selected) ComponentTokens.textPrimary else ComponentTokens.textSecondary,
                fontFamily = InkFonts.composeFamily,
                fontSize = 13.sp,
            ),
        )
    }
}

@Composable
private fun CheckBanner(message: String?, onCancel: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs)
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
    ) {
        androidx.compose.foundation.text.BasicText(
            text = message ?: stringResource(R.string.check_select_source),
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontFamily = InkFonts.composeFamily,
                fontSize = 13.sp,
            ),
            modifier = Modifier.weight(1f),
        )
        InkButton(text = stringResource(R.string.cancel), variant = InkButtonVariant.GHOST, onClick = onCancel)
    }
}

/**
 * 离线轻提示条：本地已有缓存条目时叠在列表顶部，只提示不遮挡、不拦截条目手势。
 * 文案复用既有 R.string.empty_offline，与 [InkEmptyState] offline 档回落串同源；
 * 条身不挂 clickable / combinedClickable，行点击与长按入口照常可用。
 */
@Composable
private fun OfflineCacheBanner() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs)
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
    ) {
        Box(
            Modifier
                .size(4.dp)
                .clip(RoundedCornerShape(50))
                .background(ComponentTokens.brandCopper),
        )
        androidx.compose.foundation.text.BasicText(
            text = stringResource(R.string.empty_offline),
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontFamily = InkFonts.composeFamily,
                fontSize = 13.sp,
            ),
        )
    }
}

// ───────────────────────────── 列表 / 状态 ─────────────────────────────

@Composable
private fun SourceList(
    state: SourceManageUiState,
    callbacks: SourceManageCallbacks,
    actions: SourceManageActions,
) {
    var lastHost by remember { mutableStateOf<String?>(null) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
        contentPadding = PaddingValues(
            start = ComponentTokens.spaceSm, end = ComponentTokens.spaceSm, top = ComponentTokens.spaceXs, bottom = 96.dp,
        ),
    ) {
        items(state.items, key = { it.bookSourceUrl }) { source ->
            val host = callbacks.hostLabelOf(source.bookSourceUrl)
            val showHostHeader = state.groupByDomain && host != lastHost
            lastHost = host
            SourceManageRow(
                source = source,
                selected = source.bookSourceUrl in state.selected,
                inSelectionMode = state.inSelectionMode,
                showHostHeader = showHostHeader,
                hostLabel = host,
                showCheckStatus = state.showCheckStatus,
                showBookshelfCount = state.showBookshelfCount,
                bookshelfCount = state.bookshelfCounts[source.bookSourceUrl] ?: 0,
                onToggleSelect = { callbacks.onToggleSelect(source.bookSourceUrl) },
                onOpenEdit = { actions.onEdit(source) },
                onToggleEnable = { callbacks.onToggleEnable(it, source) },
                onMore = { callbacks.onOpenSheet(ManageSheet.ItemActions(source.bookSourceUrl)) },
            )
        }
    }
}

@Composable
private fun LoadingBody() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            InkLoadingDots()
            Spacer(Modifier.height(ComponentTokens.spaceSm))
            androidx.compose.foundation.text.BasicText(
                text = stringResource(R.string.loading),
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 13.sp,
                ),
            )
        }
    }
}

@Composable
private fun EmptyBody(state: SourceManageUiState, onAdd: () -> Unit, onRetry: () -> Unit) {
    // 空态档位由状态层纯推导：错误 > 离线 > 检索无果 > 空库（见 SourceManageUiState.emptySlot）。
    when (state.emptySlot) {
        SourceManageEmptySlot.ERROR -> InkEmptyState(
            message = state.error.orEmpty(),
            actionLabel = stringResource(R.string.retry),
            onAction = onRetry,
        )

        SourceManageEmptySlot.OFFLINE -> InkEmptyState(
            // 离线文案复用 InkEmptyState 既有 offline 档回落字面量「当前离线，展示缓存内容」，
            // 不新造 string key；重试入口取既有 R.string.retry。
            message = "",
            offline = true,
            actionLabel = stringResource(R.string.retry),
            onAction = onRetry,
        )

        SourceManageEmptySlot.QUERY_EMPTY -> InkEmptyState(
            message = stringResource(R.string.source_empty_filter),
        )

        SourceManageEmptySlot.ALL_EMPTY -> InkEmptyState(
            message = stringResource(R.string.source_empty_all),
            actionLabel = stringResource(R.string.add_book_source),
            onAction = onAdd,
        )
    }
}

// ───────────────────────────── 多选底栏 ─────────────────────────────

@Composable
private fun SelectionBar(
    state: SourceManageUiState,
    callbacks: SourceManageCallbacks,
    actions: SourceManageActions,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ComponentTokens.bgSurface)
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
    ) {
        androidx.compose.foundation.text.BasicText(
            text = "${state.selected.size}/${state.items.size}",
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontFamily = InkFonts.composeFamily,
                fontSize = 14.sp,
            ),
            modifier = Modifier.weight(1f),
        )
        InkButton(
            text = stringResource(R.string.select_all),
            variant = InkButtonVariant.SECONDARY,
            onClick = callbacks::onSelectAll,
        )
        InkButton(
            text = stringResource(R.string.delete),
            variant = InkButtonVariant.GHOST,
            onClick = callbacks::onDeleteSelection,
        )
        InkButton(
            text = stringResource(R.string.source_more),
            variant = InkButtonVariant.SECONDARY,
            onClick = {
                callbacks.onOpenSheet(ManageSheet.SelectionActions(state.selection))
            },
        )
    }
}
