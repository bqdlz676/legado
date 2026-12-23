package io.legado.app.ui.highlight

import android.os.Bundle
import androidx.activity.viewModels
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.viewbinding.ViewBinding
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.base.VMBaseActivity
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.HighlightRule
import io.legado.app.data.entities.HighlightRuleFile
import io.legado.app.databinding.DialogEditTextBinding
import io.legado.app.help.DirectLinkUpload
import io.legado.app.lib.dialogs.alert
import io.legado.app.model.ReadBook
import io.legado.app.ui.association.ImportHighlightRuleDialog
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.highlight.edit.HighlightRuleEditDialog
import io.legado.app.utils.GSON
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.sendToClip
import io.legado.app.utils.share
import io.legado.app.utils.stackTraceStr
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

/**
 * 高亮 / 划线规则管理（落文 Compose 壳宿主）。
 *
 * 走 [BaseActivity] 双路分派：[isComposeContentView] = true，根视图由 [renderCompose] 的
 * `setContent` 装配，不再挂 ViewBinding / RecyclerView。规则流、启停、置顶置底、删除、导入导出、
 * 分组过滤、批量多选动作仍走 [HighlightRuleViewModel] 与 `highlightRuleDao`；旧 `HighlightRuleAdapter`
 * / XML 保留为 legacy 壳，不在运行时双挂。
 *
 * 拖拽排序 / 滑动连选沿用旧 `ItemTouchHelper` / `DragSelectTouchHelper` 的路径本轮未在 Compose
 * 壳重写（见回执遗留）；行内置顶 / 置底 / 删除与批量启停 / 排序 / 导出 / 分享 / 删除全部保留。
 */
class HighlightRuleActivity : VMBaseActivity<ViewBinding, HighlightRuleViewModel>() {

    override val viewModel by viewModels<HighlightRuleViewModel>()

    override val isComposeContentView = true

    private val allRules = mutableStateListOf<HighlightRule>()
    private var activeGroup: String? by mutableStateOf(null)
    private val selectedUuids = mutableStateListOf<String>()

    private val importDoc = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri -> showDialogFragment(ImportHighlightRuleDialog(uri.toString())) }
    }
    private val exportResult = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            val url = uri.toString()
            alert(R.string.export_success) {
                if (url.isAbsUrl()) {
                    setMessage(DirectLinkUpload.getSummary())
                }
                val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                    editView.hint = getString(R.string.path)
                    editView.setText(url)
                }
                customView { alertBinding.root }
                okButton { sendToClip(url) }
            }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        observeData()
    }

    override fun renderCompose() {
        setContent {
            HighlightRuleScreen(
                rules = visibleRules(),
                selection = selectionSnapshot(),
                onBack = { onBackPressedDispatcher.onBackPressed() },
                onAdd = ::onAddRule,
                onImportLocal = ::importLocal,
                onExportAll = { exportRules(allRules.toList()) },
                onGroupManage = { showDialogFragment<HighlightGroupManageDialog>() },
                onGroupFilter = ::showGroupFilter,
                onToggleSelect = ::toggleRule,
                onSelectAll = ::selectAll,
                onRevertSelection = ::revertSelection,
                onSwitch = ::switchRule,
                onEdit = ::openEdit,
                onTop = ::topRule,
                onBottom = ::bottomRule,
                onDelete = ::deleteRule,
                onEnableSelection = ::enableSelection,
                onDisableSelection = ::disableSelection,
                onTopSelection = ::topSelection,
                onBottomSelection = ::bottomSelection,
                onExportSelection = { exportRules(selectionSnapshot()) },
                onShareSelection = { shareRules(selectionSnapshot()) },
                onDeleteSelection = ::deleteSelection,
            )
        }
    }

    private fun observeData() {
        lifecycleScope.launch {
            appDb.highlightRuleDao.flowAll()
                .catch { AppLog.put("高亮规则界面更新数据出错", it) }
                .flowOn(IO)
                .conflate()
                .collect { rules ->
                    allRules.clear()
                    allRules.addAll(rules)
                    pruneStaleGroup()
                }
        }
    }

    private fun pruneStaleGroup() {
        val group = activeGroup ?: return
        if (group != UNGROUPED && allRules.none { it.group == group }) {
            activeGroup = null
        }
    }

    private fun visibleRules(): List<HighlightRule> {
        pruneStaleGroup()
        return when (val group = activeGroup) {
            null -> allRules.toList()
            UNGROUPED -> allRules.filter { it.group.isNullOrBlank() }
            else -> allRules.filter { it.group == group }
        }
    }

    // ── 顶部菜单动作（旧 highlight_rule.xml 五条） ──

    private fun onAddRule() {
        showDialogFragment(HighlightRuleEditDialog.create(pattern = ""))
    }

    private fun importLocal() {
        importDoc.launch {
            mode = HandleFileContract.FILE
            allowExtensions = arrayOf("json")
        }
    }

    private fun showGroupFilter() {
        lifecycleScope.launch(IO) {
            val groups = appDb.highlightRuleDao.flowGroups().first()
            val choices = listOf(
                GroupChoice(getString(R.string.all), null),
                GroupChoice(getString(R.string.no_group), UNGROUPED),
            ) + groups.map { GroupChoice("[$it]", it) }
            launch(kotlinx.coroutines.Dispatchers.Main) {
                alert(titleResource = R.string.highlight_rule_group_filter) {
                    items(choices) { _, choice, _ ->
                        activeGroup = choice.value
                    }
                }
            }
        }
    }

    // ── 行内动作 ──

    private fun switchRule(rule: HighlightRule, enabled: Boolean) {
        viewModel.update(rule.copy(isEnabled = enabled))
            .onSuccess { ReadBook.upHighlightRules() }
    }

    private fun openEdit(rule: HighlightRule) {
        showDialogFragment(HighlightRuleEditDialog.edit(rule.id))
    }

    private fun toggleRule(rule: HighlightRule, selected: Boolean) =
        selectRule(rule.uuid, selected)

    private fun topRule(rule: HighlightRule) {
        viewModel.toTop(rule).onSuccess { ReadBook.upHighlightRules() }
    }

    private fun bottomRule(rule: HighlightRule) {
        viewModel.toBottom(rule).onSuccess { ReadBook.upHighlightRules() }
    }

    private fun deleteRule(rule: HighlightRule) {
        alert(R.string.highlight_rule) {
            setMessage(getString(R.string.sure_del) + "\n" + rule.getDisplayName())
            noButton()
            yesButton {
                viewModel.delete(rule).onSuccess { ReadBook.upHighlightRules() }
            }
        }
    }

    // ── 批量选择动作（旧 replace_rule_sel.xml 六条 + 主动作删除） ──

    private fun selectAll() {
        selectedUuids.clear()
        selectedUuids.addAll(visibleRules().map(HighlightRule::uuid))
    }

    private fun revertSelection() {
        val visible = visibleRules().map(HighlightRule::uuid).toSet()
        val keep = selectedUuids.filter { it in visible }.toSet()
        selectedUuids.clear()
        selectedUuids.addAll(visible - keep)
    }

    private fun enableSelection() {
        viewModel.enableSelection(selectionSnapshot(), true)
            .onSuccess { ReadBook.upHighlightRules() }
    }

    private fun disableSelection() {
        viewModel.enableSelection(selectionSnapshot(), false)
            .onSuccess { ReadBook.upHighlightRules() }
    }

    private fun topSelection() {
        viewModel.moveSelection(selectionSnapshot(), true)
            .onSuccess { ReadBook.upHighlightRules() }
    }

    private fun bottomSelection() {
        viewModel.moveSelection(selectionSnapshot(), false)
            .onSuccess { ReadBook.upHighlightRules() }
    }

    private fun deleteSelection() {
        alert(titleResource = R.string.highlight_rule, messageResource = R.string.sure_del) {
            noButton()
            yesButton {
                viewModel.delete(*selectionSnapshot().toTypedArray())
                    .onSuccess { ReadBook.upHighlightRules() }
            }
        }
    }

    private fun exportRules(rules: List<HighlightRule>) {
        if (rules.isEmpty()) {
            toastOnUi(R.string.highlight_rule_empty)
            return
        }
        exportResult.launch {
            mode = HandleFileContract.EXPORT
            fileData = HandleFileContract.FileData(
                "HighlightRules.json",
                GSON.toJson(
                    HighlightRuleFile(type = HighlightRuleFile.TYPE, rules = rules)
                ).toByteArray(),
                "application/json"
            )
        }
    }

    private fun shareRules(rules: List<HighlightRule>) {
        if (rules.isEmpty()) return
        val selected = rules.toList()
        viewModel.execute(scope = lifecycleScope) {
            File.createTempFile("highlightRules_", ".json", cacheDir).apply {
                writeText(GSON.toJson(HighlightRuleFile(type = HighlightRuleFile.TYPE, rules = selected)))
            }
        }.onSuccess {
            share(it)
        }.onError {
            toastOnUi(it.stackTraceStr)
        }
    }

    // ── 测试 / 外接件公开钩子（等价组合事实入口，不回写适配器内部态） ──

    /** 当前可见规则只读快照。 */
    fun rulesSnapshot(): List<HighlightRule> = visibleRules()

    /** 当前已选规则只读快照。 */
    fun selectionSnapshot(): List<HighlightRule> =
        visibleRules().filter { it.uuid in selectedUuids }

    /** 行内勾选切换（等价旧行 checkbox 回调）。 */
    fun selectRule(uuid: String, selected: Boolean) {
        if (selected) {
            if (uuid !in selectedUuids) selectedUuids.add(uuid)
        } else {
            selectedUuids.remove(uuid)
        }
    }

    /** 行内编辑入口（等价旧行 iv_edit 点击）。 */
    fun editRule(uuid: String) {
        visibleRules().firstOrNull { it.uuid == uuid }?.let(::openEdit)
    }

    /** 旧顶部菜单 id 路由：add / import local / export all / group manage / group filter。 */
    fun invokeTopBarAction(actionId: Int) {
        when (actionId) {
            R.id.menu_add_highlight_rule -> onAddRule()
            R.id.menu_import_local -> importLocal()
            R.id.menu_export_all -> exportRules(allRules.toList())
            R.id.menu_highlight_group_manage -> showDialogFragment<HighlightGroupManageDialog>()
            R.id.menu_highlight_group_filter -> showGroupFilter()
        }
    }

    /** 旧批量选择菜单 id 路由：enable / disable / top / bottom / export / share。 */
    fun invokeSelectionAction(actionId: Int) {
        when (actionId) {
            R.id.menu_enable_selection -> enableSelection()
            R.id.menu_disable_selection -> disableSelection()
            R.id.menu_top_sel -> topSelection()
            R.id.menu_bottom_sel -> bottomSelection()
            R.id.menu_export_selection -> exportRules(selectionSnapshot())
            R.id.menu_share_source -> shareRules(selectionSnapshot())
        }
    }

    private data class GroupChoice(val title: String, val value: String?) {
        override fun toString() = title
    }

    private companion object {
        const val UNGROUPED = "\u0000"
    }
}
