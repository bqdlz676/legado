package io.legado.app.ui.book.source.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.model.CheckSource
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.source.SourceSheetExitHost
import io.legado.app.ui.book.source.rememberSourceSheetExitController
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkHalfSheet
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 落文 · 书源管理全部半屏 Sheet（ink 皮肤体系；替代旧 PopupMenu / AlertDialog / GroupManageDialog）。
 *
 * 每个 Sheet 对应旧页一处菜单或弹窗；开关状态回读 [SourceManageUiState]，动作交 [callbacks] / [actions]。
 * 颜色一律取皮肤色板，不内联 hex。
 */
@Composable
fun ManageSheets(
    state: SourceManageUiState,
    callbacks: SourceManageCallbacks,
    actions: SourceManageActions,
) {
    when (val sheet = state.sheet) {
        ManageSheet.None -> Unit
        ManageSheet.MainOptions -> MainOptionsSheet(state, callbacks, actions)
        ManageSheet.SortOptions -> SortSheet(state, callbacks)
        ManageSheet.GroupFilters -> GroupFiltersSheet(state, callbacks)
        ManageSheet.GroupManage -> GroupManageSheet(state, callbacks)
        ManageSheet.ImportMenu -> Unit // 导入入口已并入主选项 Sheet
        ManageSheet.OnlineImport -> OnlineImportSheet(callbacks, actions)
        ManageSheet.CheckSource -> CheckSourceSheet(callbacks, actions)
        is ManageSheet.ItemActions -> ItemActionsSheet(sheet.sourceUrl, state, callbacks, actions)
        is ManageSheet.SelectionActions -> SelectionActionsSheet(sheet.selection, callbacks, actions)
        is ManageSheet.AddToGroup -> GroupInputSheet(
            title = stringResource(R.string.source_add_group_title),
            groups = state.groups,
            confirm = { name -> callbacks.onAddToGroups(sheet.selection, name) },
            onDismiss = callbacks::onCloseSheet,
        )
        is ManageSheet.RemoveFromGroup -> GroupInputSheet(
            title = stringResource(R.string.source_remove_group_title),
            groups = state.groups,
            confirm = { name -> callbacks.onRemoveFromGroups(sheet.selection, name) },
            onDismiss = callbacks::onCloseSheet,
        )
        is ManageSheet.ExportResult -> ExportResultSheet(sheet, actions, callbacks::onCloseSheet)
    }
}

// ───────────────────────────── 主选项 ─────────────────────────────

@Composable
private fun MainOptionsSheet(
    state: SourceManageUiState,
    callbacks: SourceManageCallbacks,
    actions: SourceManageActions,
) {
    val exit = rememberSourceSheetExitController()
    LaunchedEffect(Unit) { if (exit.canOpen) exit.open() }
    SourceSheetExitHost(controller = exit, onFinished = callbacks::onCloseSheet) {
        InkHalfSheet(visible = exit.visible, onDismiss = { exit.beginExit() }, title = stringResource(R.string.book_source_manage_title), content = {
            Column {
                SheetRow(label = stringResource(R.string.add_book_source), onClick = actions::onAddSource)
                SheetRow(label = stringResource(R.string.js_source_new), onClick = actions::onAddJsSource)
                SheetRow(label = stringResource(R.string.import_local), onClick = actions::onImportLocal)
                // 同屏导航切换：关闭本层后直接打开下一级 Sheet，沿用旧直摘口径（config N3 先例）。
                SheetRow(label = stringResource(R.string.import_on_line), onClick = {
                    callbacks.onCloseSheet()
                    callbacks.onOpenSheet(ManageSheet.OnlineImport)
                })
                SheetRow(label = stringResource(R.string.import_by_qr_code), onClick = actions::onImportQr)
                SheetRow(label = stringResource(R.string.group_manage), onClick = {
                    callbacks.onCloseSheet()
                    callbacks.onOpenSheet(ManageSheet.GroupManage)
                })
                SheetRow(label = stringResource(R.string.sort), onClick = {
                    callbacks.onCloseSheet()
                    callbacks.onOpenSheet(ManageSheet.SortOptions)
                })
                SheetRow(label = stringResource(R.string.menu_action_group), onClick = {
                    callbacks.onCloseSheet()
                    callbacks.onOpenSheet(ManageSheet.GroupFilters)
                })
                SheetToggle(
                    label = stringResource(R.string.group_sources_by_domain),
                    checked = state.groupByDomain,
                    onToggle = callbacks::onToggleGroupByDomain,
                )
                SheetToggle(
                    label = stringResource(R.string.show_source_check_status),
                    checked = state.showCheckStatus,
                    onToggle = callbacks::onToggleShowCheckStatus,
                )
                SheetToggle(
                    label = stringResource(R.string.show_source_bookshelf_count),
                    checked = state.showBookshelfCount,
                    onToggle = callbacks::onToggleShowBookshelfCount,
                )
                SheetToggle(
                    label = stringResource(R.string.block_source_navigation),
                    checked = state.blockSourceNavigation,
                    onToggle = { callbacks.onToggleBlockSourceNavigation() },
                )
                SheetRow(label = stringResource(R.string.help), onClick = actions::onHelp)
            }
        })
    }
}

// ───────────────────────────── 排序 ─────────────────────────────

@Composable
private fun SortSheet(state: SourceManageUiState, callbacks: SourceManageCallbacks) {
    val exit = rememberSourceSheetExitController()
    LaunchedEffect(Unit) { if (exit.canOpen) exit.open() }
    val options = listOf(
        BookSourceSort.Default to stringResource(R.string.sort_manual),
        BookSourceSort.Weight to stringResource(R.string.sort_auto),
        BookSourceSort.Name to stringResource(R.string.sort_by_name),
        BookSourceSort.Url to stringResource(R.string.sort_by_url),
        BookSourceSort.Update to stringResource(R.string.sort_by_lastUpdateTime),
        BookSourceSort.Respond to stringResource(R.string.sort_by_respondTime),
        BookSourceSort.Enable to stringResource(R.string.is_enabled),
    )
    SourceSheetExitHost(controller = exit, onFinished = callbacks::onCloseSheet) {
        InkHalfSheet(visible = exit.visible, onDismiss = { exit.beginExit() }, title = stringResource(R.string.sort), content = {
            Column {
                options.forEach { (sort, label) ->
                    SheetRow(
                        label = label,
                        checked = state.sort == sort,
                        onClick = { callbacks.onSetSort(sort); exit.beginExit() },
                    )
                }
                SheetToggle(
                    label = stringResource(R.string.sort_desc),
                    checked = !state.ascending,
                    onToggle = { callbacks.onToggleAscending() },
                )
            }
        })
    }
}

// ───────────────────────────── 分组筛选 ─────────────────────────────

@Composable
private fun GroupFiltersSheet(state: SourceManageUiState, callbacks: SourceManageCallbacks) {
    val exit = rememberSourceSheetExitController()
    LaunchedEffect(Unit) { if (exit.canOpen) exit.open() }
    SourceSheetExitHost(controller = exit, onFinished = callbacks::onCloseSheet) {
        InkHalfSheet(visible = exit.visible, onDismiss = { exit.beginExit() }, title = stringResource(R.string.menu_action_group), content = {
            Column {
                val presets = listOf(
                    SourcePreset.ENABLED to stringResource(R.string.enabled),
                    SourcePreset.DISABLED to stringResource(R.string.disabled),
                    SourcePreset.LOGIN to stringResource(R.string.need_login),
                    SourcePreset.NO_GROUP to stringResource(R.string.no_group),
                    SourcePreset.EXPLORE_ENABLED to stringResource(R.string.enabled_explore),
                    SourcePreset.EXPLORE_DISABLED to stringResource(R.string.disabled_explore),
                )
                presets.forEach { (preset, label) ->
                    SheetRow(
                        label = label,
                        checked = state.preset == preset,
                        onClick = { callbacks.onSelectPreset(preset, null); exit.beginExit() },
                    )
                }
                state.groups.forEach { group ->
                    SheetRow(
                        label = group,
                        checked = state.preset == SourcePreset.GROUP && state.groupName == group,
                        onClick = { callbacks.onSelectPreset(SourcePreset.GROUP, group); exit.beginExit() },
                    )
                }
            }
        })
    }
}

// ───────────────────────────── 分组管理 ─────────────────────────────

@Composable
private fun GroupManageSheet(state: SourceManageUiState, callbacks: SourceManageCallbacks) {
    var renaming by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var newGroup by remember { mutableStateOf("") }
    val exit = rememberSourceSheetExitController()
    val palette = LocalSkin.current.palette
    LaunchedEffect(Unit) { if (exit.canOpen) exit.open() }
    SourceSheetExitHost(controller = exit, onFinished = callbacks::onCloseSheet) {
        InkHalfSheet(visible = exit.visible, onDismiss = { exit.beginExit() }, title = stringResource(R.string.group_manage), content = {
        Column {
            if (state.groups.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.text.BasicText(
                        text = stringResource(R.string.source_empty_filter),
                        style = TextStyle(
                            color = Color(palette.textTertiary),
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 13.sp,
                        ),
                    )
                }
            }
            state.groups.forEach { group ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Box(Modifier.weight(1f)) {
                        SheetRow(label = group, onClick = {})
                    }
                    Box(
                        Modifier
                            .size(48.dp)
                            .clickable {
                                renaming = group
                                renameText = group
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.foundation.text.BasicText(
                            text = stringResource(R.string.group_edit),
                            style = TextStyle(color = Color(palette.textSecondary), fontFamily = InkFonts.composeFamily, fontSize = 13.sp),
                        )
                    }
                    Box(
                        Modifier
                            .size(48.dp)
                            .clickable { callbacks.onDeleteGroup(group) },
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.foundation.text.BasicText(
                            text = stringResource(R.string.delete),
                            style = TextStyle(color = Color(palette.warn), fontFamily = InkFonts.composeFamily, fontSize = 13.sp),
                        )
                    }
                }
            }
            if (renaming != null) {
                Spacer(Modifier.height(10.dp))
                SheetTextField(value = renameText, onValueChange = { renameText = it }, hint = renaming!!)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InkButton(
                        text = stringResource(R.string.sure_rename),
                        modifier = Modifier.weight(1f),
                        enabled = renameText.isNotBlank(),
                        onClick = {
                            callbacks.onRenameGroup(renaming!!, renameText.trim())
                            renaming = null
                            renameText = ""
                        },
                    )
                    InkButton(
                        text = stringResource(R.string.cancel),
                        variant = InkButtonVariant.SECONDARY,
                        onClick = { renaming = null; renameText = "" },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            SheetTextField(
                value = newGroup,
                onValueChange = { newGroup = it },
                hint = stringResource(R.string.source_group_name_hint),
            )
            Spacer(Modifier.height(10.dp))
            InkButton(
                text = stringResource(R.string.add_group),
                onClick = {
                    if (newGroup.isNotBlank()) {
                        callbacks.onAddGroup(newGroup.trim())
                        newGroup = ""
                    }
                },
            )
        }
        })
    }
}

// ───────────────────────────── 在线导入 ─────────────────────────────

@Composable
private fun OnlineImportSheet(callbacks: SourceManageCallbacks, actions: SourceManageActions) {
    var url by remember { mutableStateOf("") }
    val history = callbacks.cachedImportUrls()
    val exit = rememberSourceSheetExitController()
    val palette = LocalSkin.current.palette
    LaunchedEffect(Unit) { if (exit.canOpen) exit.open() }
    SourceSheetExitHost(controller = exit, onFinished = callbacks::onCloseSheet) {
        InkHalfSheet(visible = exit.visible, onDismiss = { exit.beginExit() }, title = stringResource(R.string.import_on_line), content = {
        Column {
            SheetTextField(value = url, onValueChange = { url = it }, hint = stringResource(R.string.source_online_import_hint))
            Spacer(Modifier.height(10.dp))
            history.forEach { item ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        SheetRow(label = item, onClick = { url = item })
                    }
                    Box(
                        Modifier.size(48.dp).clickable { callbacks.onRemoveCachedImportUrl(item) },
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.foundation.text.BasicText(
                            text = "×",
                            style = TextStyle(color = Color(palette.warn), fontFamily = InkFonts.composeFamily),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            InkButton(
                text = stringResource(R.string.import_on_line),
                onClick = {
                    val target = url.trim()
                    if (target.isNotBlank()) {
                        callbacks.onRememberImportUrl(target)
                        actions.onImportOnline(target)
                        exit.beginExit()
                    }
                },
            )
        }
        })
    }
}

// ───────────────────────────── 校验 ─────────────────────────────

@Composable
private fun CheckSourceSheet(callbacks: SourceManageCallbacks, actions: SourceManageActions) {
    var keyword by remember { mutableStateOf(CheckSource.keyword) }
    val exit = rememberSourceSheetExitController()
    LaunchedEffect(Unit) { if (exit.canOpen) exit.open() }
    SourceSheetExitHost(controller = exit, onFinished = callbacks::onCloseSheet) {
        InkHalfSheet(visible = exit.visible, onDismiss = { exit.beginExit() }, title = stringResource(R.string.check_select_source), content = {
        Column {
            SheetTextField(
                value = keyword,
                onValueChange = { keyword = it },
                hint = stringResource(R.string.source_check_keyword_hint),
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                InkButton(
                    text = stringResource(R.string.check_select_source),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        actions.onCheckSource(keyword.ifBlank { CheckSource.keyword })
                        exit.beginExit()
                    },
                )
                InkButton(
                    text = stringResource(R.string.check_source_config),
                    variant = InkButtonVariant.SECONDARY,
                    onClick = actions::onShowCheckConfig,
                )
            }
        }
        })
    }
}

// ───────────────────────────── 单条操作 ─────────────────────────────

@Composable
private fun ItemActionsSheet(
    sourceUrl: String,
    state: SourceManageUiState,
    callbacks: SourceManageCallbacks,
    actions: SourceManageActions,
) {
    val source = state.items.firstOrNull { it.bookSourceUrl == sourceUrl } ?: return
    val exit = rememberSourceSheetExitController()
    LaunchedEffect(Unit) { if (exit.canOpen) exit.open() }
    SourceSheetExitHost(controller = exit, onFinished = callbacks::onCloseSheet) {
        InkHalfSheet(visible = exit.visible, onDismiss = { exit.beginExit() }, title = source.bookSourceName, content = {
        Column {
            SheetRow(
                label = stringResource(R.string.to_top),
                enabled = state.canDrag,
                onClick = { callbacks.onTopSource(listOf(source)); exit.beginExit() },
            )
            SheetRow(
                label = stringResource(R.string.to_bottom),
                enabled = state.canDrag,
                onClick = { callbacks.onBottomSource(listOf(source)); exit.beginExit() },
            )
            SheetRow(
                label = stringResource(R.string.login),
                enabled = source.hasLoginUrl,
                onClick = { actions.onLogin(source); exit.beginExit() },
            )
            SheetRow(label = stringResource(R.string.search), onClick = { actions.onSearch(source); exit.beginExit() })
            SheetRow(label = stringResource(R.string.debug), onClick = { actions.onDebug(source); exit.beginExit() })
            SheetRow(
                label = if (source.enabledExplore) {
                    stringResource(R.string.disable_explore)
                } else {
                    stringResource(R.string.enable_explore)
                },
                enabled = source.hasExploreUrl,
                onClick = {
                    callbacks.onToggleExplore(!source.enabledExplore, source)
                    exit.beginExit()
                },
            )
            SheetRow(
                label = stringResource(R.string.delete),
                danger = true,
                onClick = { callbacks.onDeleteSource(source); exit.beginExit() },
            )
        }
        })
    }
}

// ───────────────────────────── 批量操作 ─────────────────────────────

@Composable
private fun SelectionActionsSheet(
    selection: List<BookSourcePart>,
    callbacks: SourceManageCallbacks,
    actions: SourceManageActions,
) {
    val exit = rememberSourceSheetExitController()
    LaunchedEffect(Unit) { if (exit.canOpen) exit.open() }
    SourceSheetExitHost(controller = exit, onFinished = callbacks::onCloseSheet) {
        InkHalfSheet(visible = exit.visible, onDismiss = { exit.beginExit() }, title = stringResource(R.string.source_selection_count, selection.size), content = {
        Column {
            SheetRow(label = stringResource(R.string.enable_selection), onClick = { callbacks.onEnableSelection(); exit.beginExit() })
            SheetRow(label = stringResource(R.string.disable_selection), onClick = { callbacks.onDisableSelection(); exit.beginExit() })
            SheetRow(label = stringResource(R.string.revert_selection), onClick = { callbacks.onRevertSelection(); exit.beginExit() })
            SheetRow(label = stringResource(R.string.enable_explore), onClick = { callbacks.onEnableSelectExplore(); exit.beginExit() })
            SheetRow(label = stringResource(R.string.disable_explore), onClick = { callbacks.onDisableSelectExplore(); exit.beginExit() })
            // 同屏导航切换：打开下一级分组 Sheet，沿用旧直摘口径（config N3 先例）。
            SheetRow(
                label = stringResource(R.string.add_group),
                onClick = { callbacks.onOpenSheet(ManageSheet.AddToGroup(selection)) },
            )
            SheetRow(
                label = stringResource(R.string.remove_group),
                onClick = { callbacks.onOpenSheet(ManageSheet.RemoveFromGroup(selection)) },
            )
            SheetRow(label = stringResource(R.string.selection_to_top), onClick = { callbacks.onTopSource(selection); exit.beginExit() })
            SheetRow(label = stringResource(R.string.selection_to_bottom), onClick = { callbacks.onBottomSource(selection); exit.beginExit() })
            SheetRow(label = stringResource(R.string.export_selection), onClick = { actions.onExport(selection); exit.beginExit() })
            SheetRow(label = stringResource(R.string.share_selected_source), onClick = { actions.onShare(selection); exit.beginExit() })
            SheetRow(label = stringResource(R.string.check_select_source), onClick = {
                callbacks.onOpenSheet(ManageSheet.CheckSource)
            })
            SheetRow(label = stringResource(R.string.check_selected_interval), onClick = { callbacks.onSelectCheckedInterval(); exit.beginExit() })
        }
        })
    }
}

// ───────────────────────────── 分组输入 ─────────────────────────────

@Composable
private fun GroupInputSheet(
    title: String,
    groups: List<String>,
    confirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    val exit = rememberSourceSheetExitController()
    LaunchedEffect(Unit) { if (exit.canOpen) exit.open() }
    SourceSheetExitHost(controller = exit, onFinished = onDismiss) {
        InkHalfSheet(visible = exit.visible, onDismiss = { exit.beginExit() }, title = title, content = {
        Column {
            SheetTextField(value = name, onValueChange = { name = it }, hint = stringResource(R.string.source_group_name_hint))
            Spacer(Modifier.height(8.dp))
            groups.forEach { group ->
                SheetRow(label = group, onClick = { name = group })
            }
            Spacer(Modifier.height(10.dp))
            InkButton(
                text = title,
                enabled = name.isNotBlank(),
                onClick = {
                    if (name.isNotBlank()) {
                        confirm(name.trim())
                        exit.beginExit()
                    }
                },
            )
        }
        })
    }
}

// ───────────────────────────── 导出结果 ─────────────────────────────

@Composable
private fun ExportResultSheet(
    sheet: ManageSheet.ExportResult,
    actions: SourceManageActions,
    onDismiss: () -> Unit,
) {
    val exit = rememberSourceSheetExitController()
    val palette = LocalSkin.current.palette
    LaunchedEffect(Unit) { if (exit.canOpen) exit.open() }
    SourceSheetExitHost(controller = exit, onFinished = onDismiss) {
        InkHalfSheet(visible = exit.visible, onDismiss = { exit.beginExit() }, title = stringResource(R.string.source_export_title), content = {
        Column {
            androidx.compose.foundation.text.BasicText(
                text = sheet.fileName,
                style = TextStyle(color = Color(palette.textPrimary), fontFamily = InkFonts.composeTitleFamily, fontSize = 15.sp),
            )
            Spacer(Modifier.height(6.dp))
            androidx.compose.foundation.text.BasicText(
                text = sheet.uriText,
                style = TextStyle(color = Color(palette.textSecondary), fontFamily = InkFonts.composeFamily, fontSize = 12.sp),
            )
            if (sheet.summary.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                androidx.compose.foundation.text.BasicText(
                    text = sheet.summary,
                    style = TextStyle(color = Color(palette.textTertiary), fontFamily = InkFonts.composeFamily, fontSize = 12.sp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                InkButton(
                    text = stringResource(R.string.source_copy_path),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                    onClick = { actions.onCopyText(sheet.uriText) },
                )
                if (sheet.isRemote) {
                    InkButton(
                        text = stringResource(R.string.source_share_passphrase),
                        variant = InkButtonVariant.SECONDARY,
                        modifier = Modifier.weight(1f),
                        onClick = { actions.onPassphraseShare(sheet.uriText) },
                    )
                }
            }
        }
        })
    }
}

// ───────────────────────────── 通用行 / 输入 ─────────────────────────────

@Composable
private fun SheetRow(
    label: String,
    onClick: () -> Unit,
    checked: Boolean = false,
    enabled: Boolean = true,
    danger: Boolean = false,
) {
    val palette = LocalSkin.current.palette
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightInMin48()
            .clip(RoundedCornerShape(20.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.text.BasicText(
                text = label,
                style = TextStyle(
                    color = when {
                        !enabled -> Color(palette.textTertiary)
                        danger -> Color(palette.warn)
                        else -> Color(palette.textPrimary)
                    },
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 15.sp,
                ),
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

@Composable
private fun SheetToggle(label: String, checked: Boolean, onToggle: () -> Unit) {
    SheetRow(label = label, checked = checked, onClick = onToggle)
}

@Composable
private fun SheetTextField(value: String, onValueChange: (String) -> Unit, hint: String) {
    val palette = LocalSkin.current.palette
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(palette.paperRaised))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            cursorBrush = SolidColor(Color(palette.accent)),
            textStyle = TextStyle(color = Color(palette.textPrimary), fontFamily = InkFonts.composeFamily, fontSize = 15.sp),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    androidx.compose.foundation.text.BasicText(
                        text = hint,
                        style = TextStyle(color = Color(palette.textTertiary), fontFamily = InkFonts.composeFamily, fontSize = 15.sp),
                    )
                }
                inner()
            },
        )
    }
}

private fun Modifier.heightInMin48(): Modifier = this.then(Modifier.heightIn(min = 48.dp))
