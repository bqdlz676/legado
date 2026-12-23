package io.legado.app.ui.book.source.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.source.SourceSheetExitHost
import io.legado.app.ui.book.source.rememberSourceSheetExitController
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkHalfSheet
import io.legado.app.ui.components.InkLoadingDots
import io.legado.app.ui.components.InkToastHost
import io.legado.app.ui.components.contract.ComponentSystemParams
import io.legado.app.ui2.emptystate.EmptyStateVariants
import io.legado.app.ui2.emptystate.EmptyVariant
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 落文 · 书源编辑宿主动作（Activity 实现；纯 UI 不直接碰契约 / 编辑器 / Fragment）。
 */
interface SourceEditActions {
    fun onBack()
    fun onSave()
    fun onDebug()
    fun onLogin()
    fun onSearch()
    fun onClearCookie()
    fun onCopy()
    fun onPaste()
    fun onQr()
    fun onShareText()
    fun onShareQr()
    fun onShowLog()
    fun onHelp()
    fun onSetVariable()
    fun onFullscreenEdit(tab: EditTab, field: EditField)
    fun onInsertUrlOption()
    fun onInsertGroup()
    fun onSelectFile()
    fun onShowDoc(name: String)
}

/**
 * 落文 · 书源编辑屏 state-only 回调契约。
 *
 * 〔为什么拆出来〕纯数据 [SourceEditUiState] 之外的全部副作用出口统一收口到本接口：
 * VM 壳逐方法委托；Paparazzi / JVM 单测可传桩实现直接出帧，不再构造需要 Application、
 * Room DAO 回填的 [SourceEditViewModel]。每个成员与旧 VM 方法一一对应，语义、入参与
 * 触发时机逐条不变，本接口不新增页面行为。
 */
interface SourceEditCallbacks {
    /** 选项面板变更（旧 vm.updateOptions） */
    fun onUpdateOptions(transform: EditOptions.() -> EditOptions)
    /** 字段值变更（旧 vm.updateField） */
    fun onUpdateField(tab: EditTab, key: String, value: String?)
    /** 记录最近聚焦字段（旧 vm.updateActiveField） */
    fun onFocusField(tab: EditTab, key: String?)
    /** 收起轻提示（旧 vm.dismissToast） */
    fun onDismissToast(id: Long)
    /** 自动补全开关切换（旧 vm.toggleAutoComplete） */
    fun onToggleAutoComplete()
}

/**
 * 落文 · 书源编辑页（ink 皮肤体系；替代旧 BookSourceEditActivity + BookSourceEditAdapter + TabLayout）。
 *
 * 覆盖旧页全部字段：基本 13、搜索 11、发现 10、详情 11、目录 10、正文 13、段评 20，
 * 以及选项面板 6 开关 + 类型选择；错误就地提示，长规则字段可进全屏编辑器。
 * 颜色一律取皮肤色板；空分组回落 [EmptyStateVariants]。
 *
 * 本重载为 state-only 槽：只吃纯数据 [state] 与 [callbacks] 副作用出口，不持有 ViewModel；
 * 帧覆盖 / 单测可直接构造出帧。VM 绑定由同名 [SourceEditScreen] 壳重载完成。
 *
 * [initialOverflowOpen] 为帧覆盖预留的初始半屏展开位：默认 false，与原
 * `mutableStateOf(false)` 逐字节等价；既有调用点逐条行为不变，运行时开合仍由内部状态自管。
 */
@Composable
fun SourceEditScreen(
    state: SourceEditUiState,
    callbacks: SourceEditCallbacks,
    actions: SourceEditActions,
    typeLabels: List<String>,
    modifier: Modifier = Modifier,
    initialOverflowOpen: Boolean = false,
) {
    var activeTab by remember { mutableStateOf(EditTab.BASE) }
    var optionsExpanded by remember { mutableStateOf(false) }
    var overflowOpen by remember { mutableStateOf(initialOverflowOpen) }
    val overflowExit = rememberSourceSheetExitController()
    // 〔接缝〕初始展开位：种子为真时首帧把离场控制器带回在场段，等价顶栏溢出按钮点击的开闸；
    // 默认 false 不触发任何开闸，原行为不变。
    LaunchedEffect(initialOverflowOpen) {
        if (initialOverflowOpen) overflowExit.open()
    }
    val palette = LocalSkin.current.palette

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(palette.paperBase)),
    ) {
        Column(Modifier.fillMaxSize()) {
            EditHeader(
                onBack = actions::onBack,
                onSave = actions::onSave,
                saving = state.saving,
                onOverflow = {
                    if (overflowExit.canOpen) {
                        overflowOpen = true
                        overflowExit.open()
                    }
                },
            )

            if (state.loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { InkLoadingDots() }
            } else {
                OptionPanel(
                    state = state,
                    expanded = optionsExpanded,
                    onToggleExpand = { optionsExpanded = !optionsExpanded },
                    typeLabels = typeLabels,
                    onOptions = callbacks::onUpdateOptions,
                )

                TabRow(activeTab = activeTab, onSelect = { activeTab = it })

                val fields = state.fields[activeTab].orEmpty()
                if (fields.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyStateVariants(
                            variant = EmptyVariant.FirstRun,
                            description = stringResource(R.string.source_empty_filter),
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            start = 16.dp, end = 16.dp, top = 10.dp, bottom = 96.dp,
                        ),
                    ) {
                        itemsIndexed(fields, key = { _, f -> f.key }) { _, field ->
                            FieldRow(
                                field = field,
                                error = state.errors[field.key],
                                onValueChange = { callbacks.onUpdateField(activeTab, field.key, it) },
                                onFocusChange = { callbacks.onFocusField(activeTab, field.key) },
                                onFullEdit = { actions.onFullscreenEdit(activeTab, field) },
                            )
                        }
                    }
                }
            }

            if (!state.loading) {
                BottomActionBar(
                    onDebug = actions::onDebug,
                    onPaste = actions::onPaste,
                    onQr = actions::onQr,
                )
            }
        }

        InkToastHost(
            toasts = state.toasts,
            modifier = Modifier.align(Alignment.BottomCenter),
            onAction = { actions.onSave() },
            onDismiss = { callbacks.onDismissToast(it.id) },
        )

        if (overflowOpen) {
            SourceSheetExitHost(overflowExit, onFinished = { overflowOpen = false }) {
                OverflowSheet(
                    state = state,
                    callbacks = callbacks,
                    actions = actions,
                    visible = overflowExit.visible,
                    onDismiss = { overflowExit.beginExit() },
                )
            }
        }
    }
}

/**
 * VM 绑定壳：从 [vm] 取数后转成纯数据委托给 state-only 重载；
 * 点击语义、列表顺序、空态文案与旧屏逐条不变。本重载只做方法委托，不新增页面逻辑。
 */
@Composable
fun SourceEditScreen(
    state: SourceEditUiState,
    vm: SourceEditViewModel,
    actions: SourceEditActions,
    typeLabels: List<String>,
    modifier: Modifier = Modifier,
) {
    SourceEditScreen(
        state = state,
        callbacks = object : SourceEditCallbacks {
            override fun onUpdateOptions(transform: EditOptions.() -> EditOptions) =
                vm.updateOptions(transform)
            override fun onUpdateField(tab: EditTab, key: String, value: String?) =
                vm.updateField(tab, key, value)
            override fun onFocusField(tab: EditTab, key: String?) =
                vm.updateActiveField(tab, key)
            override fun onDismissToast(id: Long) = vm.dismissToast(id)
            override fun onToggleAutoComplete() = vm.toggleAutoComplete()
        },
        actions = actions,
        typeLabels = typeLabels,
        modifier = modifier,
    )
}

// ───────────────────────────── 顶栏 ─────────────────────────────

@Composable
private fun EditHeader(onBack: () -> Unit, onSave: () -> Unit, saving: Boolean, onOverflow: () -> Unit) {
    val palette = LocalSkin.current.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeaderButton(label = "←", onClick = onBack)
        androidx.compose.foundation.text.BasicText(
            text = stringResource(R.string.source_edit_title),
            style = TextStyle(
                color = Color(palette.textPrimary),
                fontSize = 19.sp,
                fontFamily = InkFonts.composeTitleFamily,
                fontWeight = FontWeight.SemiBold,
            ),
            modifier = Modifier.weight(1f),
        )
        InkButton(
            text = stringResource(R.string.action_save),
            onClick = onSave,
            enabled = !saving,
            loading = saving,
        )
        HeaderButton(label = "⋯", onClick = onOverflow)
    }
}

@Composable
private fun HeaderButton(label: String, onClick: () -> Unit) {
    val palette = LocalSkin.current.palette
    Box(
        modifier = Modifier.size(ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = label,
            style = TextStyle(color = Color(palette.textPrimary), fontFamily = InkFonts.composeFamily, fontSize = 20.sp),
        )
    }
}

// ───────────────────────────── 底部动作区 ─────────────────────────────

/**
 * 底部常驻动作区：调试 / 粘贴导入 / 扫码导入三条主路径；次要动作（登录、搜索、Cookie、
 * 复制、分享、变量、日志、帮助、插入参数 / 分组 / 文件、教程）仍收在溢出半屏内。
 */
@Composable
private fun BottomActionBar(
    onDebug: () -> Unit,
    onPaste: () -> Unit,
    onQr: () -> Unit,
) {
    val palette = LocalSkin.current.palette
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(ComponentSystemParams.RADIUS_CARD_DP.dp))
            .background(Color(palette.paperRaised)),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InkButton(
            text = stringResource(R.string.debug_source),
            onClick = onDebug,
            modifier = Modifier.weight(1f),
            variant = InkButtonVariant.SECONDARY,
        )
        InkButton(
            text = stringResource(R.string.paste_source),
            onClick = onPaste,
            modifier = Modifier.weight(1f),
            variant = InkButtonVariant.SECONDARY,
        )
        InkButton(
            text = stringResource(R.string.import_by_qr_code),
            onClick = onQr,
            modifier = Modifier.weight(1f),
            variant = InkButtonVariant.SECONDARY,
        )
    }
}

// ───────────────────────────── 选项面板 ─────────────────────────────

@Composable
private fun OptionPanel(
    state: SourceEditUiState,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    typeLabels: List<String>,
    onOptions: (EditOptions.() -> EditOptions) -> Unit,
) {
    val palette = LocalSkin.current.palette
    val options = state.options
    val summary = buildList {
        add(typeLabels.getOrElse(options.typeIndex) { typeLabels.firstOrNull().orEmpty() })
        if (options.enabled) add(stringResource(R.string.is_enable))
        if (options.enabledExplore) add(stringResource(R.string.discovery))
        if (options.enabledCookieJar) add(stringResource(R.string.auto_save_cookie))
        if (options.enabledReview) add(stringResource(R.string.review))
        if (options.eventListener) add(stringResource(R.string.is_event_listener))
        if (options.customButton) add(stringResource(R.string.custom_button))
    }.joinToString(" | ")

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(palette.paperRaised)),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                androidx.compose.foundation.text.BasicText(
                    text = stringResource(R.string.setting),
                    style = TextStyle(color = Color(palette.textPrimary), fontFamily = InkFonts.composeTitleFamily, fontSize = 15.sp),
                )
                androidx.compose.foundation.text.BasicText(
                    text = summary,
                    style = TextStyle(color = Color(palette.textTertiary), fontFamily = InkFonts.composeFamily, fontSize = 12.sp),
                )
            }
            androidx.compose.foundation.text.BasicText(
                text = if (expanded) "−" else "+",
                style = TextStyle(color = Color(palette.gold1), fontFamily = InkFonts.composeFamily, fontSize = 18.sp),
            )
        }

        if (expanded) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                typeLabels.forEachIndexed { index, label ->
                    TypeChip(
                        label = label,
                        selected = options.typeIndex == index,
                        onClick = { onOptions { copy(typeIndex = index) } },
                    )
                }
            }
            OptionToggle(stringResource(R.string.is_enable), options.enabled) {
                onOptions { copy(enabled = it) }
            }
            OptionToggle(stringResource(R.string.discovery), options.enabledExplore) {
                onOptions { copy(enabledExplore = it) }
            }
            OptionToggle(stringResource(R.string.auto_save_cookie), options.enabledCookieJar) {
                onOptions { copy(enabledCookieJar = it) }
            }
            OptionToggle(stringResource(R.string.review), options.enabledReview) {
                onOptions { copy(enabledReview = it) }
            }
            OptionToggle(stringResource(R.string.is_event_listener), options.eventListener) {
                onOptions { copy(eventListener = it) }
            }
            OptionToggle(stringResource(R.string.custom_button), options.customButton) {
                onOptions { copy(customButton = it) }
            }
        }
    }
}

@Composable
private fun TypeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalSkin.current.palette
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Color(palette.gold1) else Color(palette.paperBase))
            .clickable(onClick = onClick)
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        androidx.compose.foundation.text.BasicText(
            text = label,
            style = TextStyle(
                color = if (selected) Color(palette.paperBase) else Color(palette.textSecondary),
                fontFamily = InkFonts.composeFamily,
                fontSize = 13.sp,
            ),
        )
    }
}

@Composable
private fun OptionToggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val palette = LocalSkin.current.palette
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = label,
            style = TextStyle(color = Color(palette.textPrimary), fontFamily = InkFonts.composeFamily, fontSize = 14.sp),
            modifier = Modifier.weight(1f),
        )
        Box(
            Modifier
                .size(44.dp, 24.dp)
                .clip(RoundedCornerShape(50))
                .background(if (checked) Color(palette.gold1) else Color(palette.strokeHairline))
                .padding(3.dp),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(Modifier.size(18.dp).clip(RoundedCornerShape(50)).background(Color(palette.paperBase)))
        }
    }
}

// ───────────────────────────── 标签页 ─────────────────────────────

@Composable
private fun TabRow(activeTab: EditTab, onSelect: (EditTab) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        EditTab.entries.forEach { tab ->
            TypeChip(
                label = stringResource(tab.titleRes),
                selected = activeTab == tab,
                onClick = { onSelect(tab) },
            )
        }
    }
}

// ───────────────────────────── 字段行 ─────────────────────────────

@Composable
private fun FieldRow(
    field: EditField,
    error: String?,
    onValueChange: (String?) -> Unit,
    onFocusChange: () -> Unit,
    onFullEdit: () -> Unit,
) {
    val palette = LocalSkin.current.palette
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(palette.paperRaised))
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.text.BasicText(
                text = stringResource(field.labelRes),
                style = TextStyle(
                    color = if (error != null) Color(palette.warn) else Color(palette.info),
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier.size(ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp).clickable(onClick = onFullEdit),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.foundation.text.BasicText(
                    text = "⛶",
                    style = TextStyle(color = Color(palette.textSecondary), fontFamily = InkFonts.composeFamily, fontSize = 15.sp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        BasicTextField(
            value = field.value.orEmpty(),
            onValueChange = onValueChange,
            minLines = 2,
            maxLines = 6,
            cursorBrush = SolidColor(Color(palette.accent)),
            textStyle = TextStyle(
                color = Color(palette.textPrimary),
                fontFamily = InkFonts.composeFamily,
                fontSize = 15.sp,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { if (it.isFocused) onFocusChange() },
        )
        if (error != null) {
            Spacer(Modifier.height(6.dp))
            androidx.compose.foundation.text.BasicText(
                text = error,
                style = TextStyle(color = Color(palette.warn), fontFamily = InkFonts.composeFamily, fontSize = 12.sp),
            )
        }
    }
}

// ───────────────────────────── 溢出菜单 ─────────────────────────────

@Composable
private fun OverflowSheet(
    state: SourceEditUiState,
    callbacks: SourceEditCallbacks,
    actions: SourceEditActions,
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    InkHalfSheet(visible = visible, onDismiss = onDismiss, title = stringResource(R.string.source_edit_title), content = {
        Column {
            SheetAction(stringResource(R.string.edit_content), onClick = { onDismiss(); actions.onFullscreenEdit(EditTab.BASE, currentFocusedField(state)) })
            SheetAction(stringResource(R.string.debug_source), onClick = { onDismiss(); actions.onDebug() })
            SheetAction(stringResource(R.string.login), onClick = { onDismiss(); actions.onLogin() })
            SheetAction(stringResource(R.string.search), onClick = { onDismiss(); actions.onSearch() })
            SheetAction(stringResource(R.string.cookie), onClick = { onDismiss(); actions.onClearCookie() })
            SheetAction(
                label = stringResource(R.string.auto_complete),
                checked = state.autoComplete,
                onClick = { callbacks.onToggleAutoComplete() },
            )
            SheetAction(stringResource(R.string.copy_source), onClick = { onDismiss(); actions.onCopy() })
            SheetAction(stringResource(R.string.paste_source), onClick = { onDismiss(); actions.onPaste() })
            SheetAction(stringResource(R.string.set_source_variable), onClick = { onDismiss(); actions.onSetVariable() })
            SheetAction(stringResource(R.string.import_by_qr_code), onClick = { onDismiss(); actions.onQr() })
            SheetAction(stringResource(R.string.str_share), onClick = { onDismiss(); actions.onShareText() })
            SheetAction(stringResource(R.string.qr_share), onClick = { onDismiss(); actions.onShareQr() })
            SheetAction(stringResource(R.string.log), onClick = { onDismiss(); actions.onShowLog() })
            SheetAction(stringResource(R.string.help), onClick = { onDismiss(); actions.onHelp() })
            SheetAction(stringResource(R.string.url_option), onClick = { onDismiss(); actions.onInsertUrlOption() })
            SheetAction(stringResource(R.string.add_group), onClick = { onDismiss(); actions.onInsertGroup() })
            SheetAction(stringResource(R.string.select_file), onClick = { onDismiss(); actions.onSelectFile() })
            SheetAction(stringResource(R.string.source_js_tutorial), onClick = { onDismiss(); actions.onShowDoc("jsHelp") })
            SheetAction(stringResource(R.string.source_regex_tutorial), onClick = { onDismiss(); actions.onShowDoc("regexHelp") })
        }
    })
}

/** 全屏编辑未聚焦字段时的回退：取基本页首字段（旧页无焦点时 toast 提示）。 */
private fun currentFocusedField(state: SourceEditUiState): EditField {
    return state.fields[EditTab.BASE]?.firstOrNull() ?: EditField("bookSourceUrl", R.string.source_url, null)
}

@Composable
private fun SheetAction(
    label: String,
    checked: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = LocalSkin.current.palette
    Box(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .padding(horizontal = 8.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.text.BasicText(
                text = label,
                style = TextStyle(color = Color(palette.textPrimary), fontFamily = InkFonts.composeFamily, fontSize = 15.sp),
                modifier = Modifier.weight(1f),
            )
            if (checked) {
                androidx.compose.foundation.text.BasicText(
                    text = "✓",
                    style = TextStyle(color = Color(palette.gold1), fontFamily = InkFonts.composeFamily),
                )
            }
        }
    }
}
