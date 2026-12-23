package io.legado.app.ui.rss.source.edit

import android.annotation.SuppressLint
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import io.legado.app.R
import io.legado.app.base.adapter.ComposeViewHolder
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.widget.code.EditSafety
import io.legado.app.ui.widget.text.EditEntity
import io.legado.app.utils.isTrue

/**
 * RSS 源编辑列表适配器（Compose 行件通道）。
 *
 * 旧 ViewBinding 行件（`item_source_edit.xml` / `item_source_edit_check_box.xml`）已退役：
 * 文本行与复选框行分别由 [RssSourceEditFieldRow] / [RssSourceCheckRow] 承接，挂进
 * [ComposeViewHolder] 的 ComposeView；行内状态由 Compose 侧自管，适配器只做条目派发、
 * 安全态回放与回调上行。
 *
 * 安全态口径原样保留：超长 / 组合字符不进内联编辑器，只落占位预览；不可内联的行聚焦态
 * 关闭，点按 / 长按走 [onUnsafeTextEdit] 拉起全屏编辑器。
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
            EditEntity.ViewType.checkBox -> CheckBoxViewHolder(ComposeViewHolder(parent))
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
                RssSourceEditFieldRow(
                    hint = entity.hint,
                    text = presentation.text,
                    editable = !isUnsafeText,
                    maxLines = maxLines,
                    contentDescription = presentation.text.takeIf { isUnsafeText },
                    onTextChange = { entity.value = it },
                    onOpenFullEditor = { onUnsafeTextEdit(entity) },
                )
            }
        }

        private fun applyInteractionState() {
            itemView.isFocusable = !isUnsafeText
            itemView.isFocusableInTouchMode = !isUnsafeText
        }
    }

    class CheckBoxViewHolder(
        private val holder: ComposeViewHolder,
    ) : RecyclerView.ViewHolder(holder.itemView) {

        fun bind(editEntity: EditEntity) {
            holder.setContent {
                RssSourceCheckRow(
                    label = editEntity.hint,
                    checked = editEntity.value.isTrue(),
                    onCheckedChange = { checked ->
                        editEntity.value = checked.toString()
                    },
                )
            }
        }
    }
}
