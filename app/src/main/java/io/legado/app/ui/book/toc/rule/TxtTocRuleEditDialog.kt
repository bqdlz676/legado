package io.legado.app.ui.book.toc.rule

import android.app.Application
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.viewModels
import io.legado.app.base.BaseViewModel
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.TxtTocRule
import io.legado.app.exception.NoStackTraceException
import io.legado.app.lib.dialogs.alert
import io.legado.app.ui.components.dialog.TocRuleEditDialog
import io.legado.app.ui.components.dialog.TocRuleEditState
import io.legado.app.utils.GSON
import io.legado.app.utils.setLayout
import io.legado.app.utils.sendToClip
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.getClipText
import io.legado.app.utils.printOnDebug
import kotlinx.coroutines.Dispatchers
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

/**
 * 目录规则编辑弹窗（旧 `dialog_toc_regex_edit.xml` / `DialogTocRegexEditBinding` 链已替换为
 * Compose [TocRuleEditDialog]）。
 *
 * 对外口径逐字保留：`TxtTocRuleEditDialog()` 与 `TxtTocRuleEditDialog(id: Long?)` 构造、
 * [Callback.saveTxtTocRule] 归宿不变；规则实体由宿主 VM 从 DAO 回显，四槽变更回写快照，
 * 保存前名称非空 + 正则可编译校验归宿主；剪贴板读写、Room 读写归宿主 VM，组合层不持 Context/DAO。
 */
class TxtTocRuleEditDialog() : DialogFragment() {

    constructor(id: Long?) : this() {
        id ?: return
        arguments = Bundle().apply {
            putLong("id", id)
        }
    }

    private val viewModel by viewModels<ViewModel>()

    /** 表单快照：初值为空白规则，VM 回显后整体替换；槽位变更经 copy 回写。 */
    private var rule by mutableStateOf(TxtTocRule())

    override fun onStart() {
        super.onStart()
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        viewModel.initData(arguments?.getLong("id")) { loaded ->
            rule = loaded ?: TxtTocRule()
        }
        return ComposeView(requireContext()).apply {
            setContent {
                TocRuleEditDialog(
                    state = TocRuleEditState(
                        name = rule.name,
                        regex = rule.rule,
                        replacement = rule.replacement,
                        example = rule.example.orEmpty(),
                    ),
                    onNameChange = { value -> rule = rule.copy(name = value) },
                    onRegexChange = { value -> rule = rule.copy(rule = value) },
                    onReplacementChange = { value -> rule = rule.copy(replacement = value) },
                    onExampleChange = { value -> rule = rule.copy(example = value) },
                    onSave = { save() },
                    onCopy = { copy() },
                    onPaste = { paste() },
                    onDismiss = { dismiss() },
                )
            }
        }
    }

    private fun save() {
        val tocRule = rule
        if (!checkValid(tocRule)) return
        callback?.saveTxtTocRule(tocRule)
        dismissAllowingStateLoss()
    }

    private fun copy() {
        context?.sendToClip(GSON.toJson(rule))
    }

    private fun paste() {
        viewModel.pasteRule { rule = it }
    }

    private fun checkValid(tocRule: TxtTocRule): Boolean {
        if (tocRule.name.isEmpty()) {
            toastOnUi("名称不能为空")
            return false
        }

        try {
            Pattern.compile(tocRule.rule, Pattern.MULTILINE)
        } catch (ex: PatternSyntaxException) {
            AppLog.put("正则语法错误或不支持(txt)：${ex.localizedMessage}", ex, true)
            return false
        }

        return true
    }

    private fun isSame(): Boolean {
        val tocRule = viewModel.tocRule ?: return rule.name.isEmpty()
        return rule.name == tocRule.name &&
            rule.rule == tocRule.rule &&
            rule.replacement == tocRule.replacement &&
            rule.example == tocRule.example
    }

    override fun dismiss() {
        if (!isSame()) {
            alert(R.string.exit) {
                setMessage(R.string.exit_no_save)
                positiveButton(R.string.yes)
                negativeButton(R.string.no) {
                    super.dismiss()
                }
            }
        } else {
            super.dismiss()
        }
    }

    private val callback: Callback?
        get() = (parentFragment as? Callback) ?: activity as? Callback

    class ViewModel(application: Application) : BaseViewModel(application) {

        var tocRule: TxtTocRule? = null

        fun initData(id: Long?, finally: (tocRule: TxtTocRule?) -> Unit) {
            if (tocRule != null) return
            execute {
                if (id == null) return@execute
                tocRule = appDb.txtTocRuleDao.get(id)
            }.onFinally {
                finally.invoke(tocRule)
            }
        }

        fun pasteRule(success: (TxtTocRule) -> Unit) {
            execute(context = Dispatchers.Main) {
                val text = context.getClipText()
                if (text.isNullOrBlank()) {
                    throw NoStackTraceException("剪贴板为空")
                }
                GSON.fromJsonObject<TxtTocRule>(text).getOrNull()
                    ?: throw NoStackTraceException("格式不对")
            }.onSuccess {
                success.invoke(it)
            }.onError {
                context.toastOnUi(it.localizedMessage ?: "Error")
                it.printOnDebug()
            }
        }
    }

    interface Callback {

        fun saveTxtTocRule(txtTocRule: TxtTocRule)

    }

}
