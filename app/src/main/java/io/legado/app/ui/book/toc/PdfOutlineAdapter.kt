package io.legado.app.ui.book.toc

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.recyclerview.widget.DiffUtil
import io.legado.app.R
import io.legado.app.base.adapter.ComposeRowAdapter
import io.legado.app.model.localBook.PdfOutlineNode
import io.legado.app.utils.longToastOnUi
import io.legado.app.ui.components.list.ChapterRow
import io.legado.app.ui.components.list.ChapterVariant

/**
 * PDF 大纲目录适配器（Compose 通道）。
 *
 * 迁移前：`DiffRecyclerAdapter<PdfOutlineRow, ItemChapterListBinding>`，行绑 `item_chapter_list.xml`。
 * 迁移后：[ComposeRowAdapter] 挂 F7 [ChapterRow]（LIST 变体）。交互原样保留：
 * - 行点击：有页码 → 打开节点；无页码且可折叠 → 触发折叠 / 展开（旧 `holder.itemView` 点击口径）
 * - 尾部箭头点击 → 折叠 / 展开（旧 `endActions` 点击）
 * - 长按 → 标题 Toast（旧 `setOnLongClickListener`）
 */
internal class PdfOutlineAdapter(
    context: Context,
    private val open: (PdfOutlineNode) -> Unit,
    private val toggle: (Int) -> Unit,
) : ComposeRowAdapter<PdfOutlineRow>(
    context = context,
    onLongClick = { item, _ -> context.longToastOnUi(outlineTitle(context, item.node)); true },
    content = { item, _ ->
        val node = item.node
        ChapterRow(
            title = outlineTitle(context, node),
            tag = node.pageIndex?.let { context.getString(R.string.pdf_outline_page, it + 1) },
            expandable = item.canToggle,
            variant = ChapterVariant.LIST,
            modifier = Modifier.fillMaxWidth(),
            onRow = {
                if (node.pageIndex != null) open(node)
                else if (item.canToggle) toggle(node.id)
            },
            onExpand = { if (item.canToggle) toggle(node.id) },
        )
    },
) {

    override val diffItemCallback: DiffUtil.ItemCallback<PdfOutlineRow> =
        object : DiffUtil.ItemCallback<PdfOutlineRow>() {
            override fun areItemsTheSame(oldItem: PdfOutlineRow, newItem: PdfOutlineRow) =
                oldItem.node.id == newItem.node.id

            override fun areContentsTheSame(oldItem: PdfOutlineRow, newItem: PdfOutlineRow) =
                oldItem == newItem
        }
}

/** 空标题兜底：与旧大纲行标题解析同口径；纯函数提顶层，避免构造期捕获子类 this。 */
private fun outlineTitle(context: Context, node: PdfOutlineNode): String =
    node.title.ifBlank { context.getString(R.string.pdf_outline_untitled) }
