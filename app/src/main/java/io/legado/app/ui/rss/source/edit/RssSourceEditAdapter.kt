package io.legado.app.ui.rss.source.edit

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import io.legado.app.R
import io.legado.app.base.adapter.ComposeViewHolder
import io.legado.app.databinding.ItemSourceEditCheckBoxBinding
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.components.dialog.DialogTextField
import io.legado.app.ui.widget.code.EditSafety
import io.legado.app.ui.widget.text.EditEntity
import io.legado.app.utils.isTrue

/**
 * RSS 源编辑列表适配器。
 *
 * 口径：文本行旧 `item_source_edit.xml` 已退役，改由共享 Compose 行件 [DialogTextField]
 * 承接；复选框行仍走旧绑定。安全态回放原样保留：超长 / 组合字符不进内联编辑器，只落
 * 占位预览，点按 / 长按走 [onUnsafeTextEdit] 拉起全屏编辑器。
 */
class RssSourceEditAdapter(
    private val onUnsafeTextEdit: (EditEntity) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    val editEntityMaxLine = AppConfig.sourceEditMaxLine

    var editEntities: ArrayList<EditEntity> = ArrayList()
        @SuppressLint("NotifyDataSetChanged")
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    override fun getItemViewType(position: Int): Int {
        val item = editEntities[position]
        return item.viewType
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
            EditEntity.ViewType.checkBox -> {
                val binding = ItemSourceEditCheckBoxBinding
                    .inflate(LayoutInflater.from(parent.context), parent, false)
                CheckBoxViewHolder(binding)
            }

            else -> EditTextViewHolder(ComposeViewHolder(parent))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (holder) {
            is CheckBoxViewHolder -> holder.bind(editEntities[position])
            is EditTextViewHolder -> holder.bind(editEntities[position])
        }
    }

    override fun getItemCount(): Int {
        return editEntities.size
    }

    inner class EditTextViewHolder(
        private val holder: ComposeViewHolder,
    ) : RecyclerView.ViewHolder(holder.itemView) {

        private var isUnsafeText = false

        init {
            holder.itemView.addOnAttachStateChangeListener(
                object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) {
                        applyInteractionState()
                    }

                    override fun onViewDetachedFromWindow(v: View) = Unit
                }
            )
        }

        fun bind(editEntity: EditEntity) {
            val rawText = editEntity.value.orEmpty()
            val presentation = if (EditSafety.isTooLongForInline(rawText)) {
                EditSafety.Presentation(
                    itemView.context.getString(
                        R.string.large_text_placeholder,
                        rawText.length,
                    ),
                    isInlineEditable = false,
                )
            } else {
                EditSafety.presentation(
                    rawText,
                    itemView.context.getString(R.string.combining_text_placeholder)
                )
            }
            isUnsafeText = !presentation.isInlineEditable

            val maxLines = if (isUnsafeText) {
                EditSafety.PREVIEW_LINES
            } else {
                editEntityMaxLine
            }
            applyInteractionState()

            val entity = editEntity
            holder.setContent {
                DialogTextField(
                    hint = entity.hint,
                    value = presentation.text,
                    onValueChange = { entity.value = it },
                    readOnly = isUnsafeText,
                    onClick = if (isUnsafeText) {
                        { onUnsafeTextEdit(entity) }
                    } else {
                        null
                    },
                    maxLines = maxLines,
                )
            }
        }

        private fun applyInteractionState() {
            itemView.isFocusable = !isUnsafeText
            itemView.isFocusableInTouchMode = !isUnsafeText
        }
    }

    class CheckBoxViewHolder(val binding: ItemSourceEditCheckBoxBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(editEntity: EditEntity) = binding.run {
            checkBox.setOnUserCheckedChangeListener(null)
            checkBox.isEnabled = true
            checkBox.isClickable = true
            checkBox.alpha = 1f
            checkBox.text = editEntity.hint
            checkBox.isChecked = editEntity.value.isTrue()
            checkBox.setOnUserCheckedChangeListener { isChecked ->
                editEntity.value = isChecked.toString()
            }
        }

    }

}
