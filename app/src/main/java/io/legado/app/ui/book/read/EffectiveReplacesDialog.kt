package io.legado.app.ui.book.read

import android.content.Context
import android.content.DialogInterface
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import io.legado.app.R
import io.legado.app.base.BaseDialogFragment
import io.legado.app.base.adapter.ComposeRowAdapter
import io.legado.app.data.appDb
import io.legado.app.data.entities.ReplaceRule
import io.legado.app.databinding.DialogRecyclerViewBinding
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.theme.primaryColor
import io.legado.app.model.ReadBook
import io.legado.app.ui.components.list.PlainTextRow
import io.legado.app.ui.components.list.PlainTrailing
import io.legado.app.ui.replace.edit.ReplaceEditActivity
import io.legado.app.utils.setLayout
import io.legado.app.utils.viewbindingdelegate.viewBinding

/**
 * 起效的替换规则
 */
class EffectiveReplacesDialog() : BaseDialogFragment(R.layout.dialog_recycler_view) {
    constructor(ids: List<Long>) : this() {
        arguments = Bundle().apply { putLongArray("sourceRuleIds", ids.toLongArray()) }
    }

    interface Callback {
        fun onEffectiveSourceRulesChanged()
    }

    private val sourceReplacement get() = arguments?.containsKey("sourceRuleIds") == true

    private val binding by viewBinding(DialogRecyclerViewBinding::bind)
    private val viewModel by activityViewModels<ReadBookViewModel>()
    private val adapter by lazy { ReplaceAdapter(requireContext()) }
    private val chineseConvert by lazy { ReplaceRule(0, "繁简转换") }

    private var isEdit = false

    private val editActivity =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == AppCompatActivity.RESULT_OK) {
                isEdit = true
            }
        }

    override fun onStart() {
        super.onStart()
        setLayout(0.9f, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        isEdit = savedInstanceState?.getBoolean("isEdit") == true
        binding.run {
            toolBar.setBackgroundColor(primaryColor)
            toolBar.setTitle(R.string.effective_replaces)
            recyclerView.layoutManager = LinearLayoutManager(requireContext())
            recyclerView.adapter = adapter
        }
        val effectiveReplaceRules = if (sourceReplacement) {
            appDb.replaceRuleDao.findByIds(*arguments!!.getLongArray("sourceRuleIds")!!)
        } else ReadBook.curTextChapter?.effectiveReplaceRules ?: emptyList()
        if (!sourceReplacement && AppConfig.chineseConverterType > 0) {
            adapter.setItems(effectiveReplaceRules + chineseConvert)
        } else {
            adapter.setItems(effectiveReplaceRules)
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        if (isEdit) {
            if (sourceReplacement) (parentFragment as? Callback)?.onEffectiveSourceRulesChanged()
            else viewModel.replaceRuleChanged()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("isEdit", isEdit)
        super.onSaveInstanceState(outState)
    }
    
    private fun showChineseConvertAlert() {
        alert(titleResource = R.string.chinese_converter) {
            items(resources.getStringArray(R.array.chinese_mode).toList()) { _, i ->
                if (AppConfig.chineseConverterType != i) {
                    AppConfig.chineseConverterType = i
                    isEdit = true
                }
            }
        }
    }

    /**
     * 起效规则列表适配器（Compose 通道）。
     *
     * 迁移前：`RecyclerAdapter<ReplaceRule, Item1lineTextAndCloseBinding>`，行绑
     * `item_1line_text_and_close.xml`。迁移后：[ComposeRowAdapter] 挂 F1 [PlainTextRow]
     * （尾部关闭槽）。交互原样保留：
     * - 整行点击 → 繁体转换弹层 / 跳转规则编辑页（旧 `binding.root.setOnClickListener`）
     * - 尾部关闭槽 → 移出当前起效列表并落库禁用（旧 `binding.icClose.setOnClickListener`）
     */
    private inner class ReplaceAdapter(context: Context) :
        ComposeRowAdapter<ReplaceRule>(
            context = context,
            content = { item, _ ->
                PlainTextRow(
                    label = item.name,
                    trailing = PlainTrailing.CLOSE,
                    trailingPainter = painterResource(R.drawable.ic_baseline_close),
                    onClick = { onRuleRowClick(item) },
                    onTrailing = { onRuleClose(item) },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
        ) {
            override val diffItemCallback: DiffUtil.ItemCallback<ReplaceRule> =
                object : DiffUtil.ItemCallback<ReplaceRule>() {
                    override fun areItemsTheSame(oldItem: ReplaceRule, newItem: ReplaceRule) =
                        oldItem.id == newItem.id

                    override fun areContentsTheSame(oldItem: ReplaceRule, newItem: ReplaceRule) =
                        oldItem == newItem
                }
        }

    private fun onRuleRowClick(item: ReplaceRule) {
        if (item == chineseConvert) {
            showChineseConvertAlert()
            return
        }
        editActivity.launch(ReplaceEditActivity.startIntent(requireContext(), item.id))
    }

    private fun onRuleClose(item: ReplaceRule) {
        isEdit = true
        adapter.setItems(adapter.getItems().filterNot { it.id == item.id })
        if (item == chineseConvert) {
            AppConfig.chineseConverterType = 0
            return
        }
        item.isEnabled = false
        appDb.replaceRuleDao.enable(item.id, false)
    }

}
