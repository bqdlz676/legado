package io.legado.app.ui.book.toc

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.recyclerview.widget.DiffUtil
import io.legado.app.base.adapter.ComposeRowAdapter
import io.legado.app.data.entities.BookHighlight
import io.legado.app.ui.components.list.TextCard

/**
 * 目录页 · 高亮标注列表适配器（Compose 通道）。
 *
 * 迁移前：`RecyclerAdapter<BookHighlight, ItemHighlightBinding>`，行绑 `item_highlight.xml`。
 * 迁移后：[ComposeRowAdapter] 挂 F5 [TextCard]；左侧色条取旧 `viewColor` 同款解析结果。
 * 交互原样保留：
 * - 整行点击 → [Callback.onClick]（旧 `binding.root.setOnClickListener`）
 * - 整行长按 → [Callback.onLongClick]（旧 `binding.root.onLongClick`）
 */
class HighlightAdapter(context: Context, private val callback: Callback) :
    ComposeRowAdapter<BookHighlight>(
        context = context,
        onLongClick = { item, _ -> callback.onLongClick(item); true },
        content = { item, _ ->
            val color = resolveBarColor(item)
            TextCard(
                title = item.chapterName,
                lines = listOfNotNull(
                    item.bookText.takeIf { it.isNotEmpty() },
                    item.note.takeIf { it.isNotEmpty() },
                ),
                accentBar = color.takeIf { it != 0 }?.let { Color(it) },
                modifier = Modifier.fillMaxWidth(),
                onRow = { callback.onClick(item) },
            )
        },
    ) {

    override val diffItemCallback: DiffUtil.ItemCallback<BookHighlight> =
        object : DiffUtil.ItemCallback<BookHighlight>() {
            override fun areItemsTheSame(oldItem: BookHighlight, newItem: BookHighlight): Boolean =
                oldItem.bookUrl == newItem.bookUrl &&
                        oldItem.chapterUrl == newItem.chapterUrl &&
                        oldItem.chapterPos == newItem.chapterPos

            override fun areContentsTheSame(oldItem: BookHighlight, newItem: BookHighlight): Boolean =
                oldItem == newItem
        }

    /** 与旧 `upHasCache` 之前的色值解析同口径：填充 → 文字 → 下划线 → 删除线 → 底色 → 强调。 */
    private fun resolveBarColor(item: BookHighlight): Int {
        val style = item.styleObj()
        return style.fill.takeIf { it != 0 }
            ?: style.textColor.takeIf { it != 0 }
            ?: style.underline?.color.takeIf { it != 0 }
            ?: style.strike?.color.takeIf { it != 0 }
            ?: style.box?.color.takeIf { it != 0 }
            ?: style.emphasis?.color.takeIf { it != 0 }
            ?: 0
    }

    interface Callback {
        fun onClick(highlight: BookHighlight)
        fun onLongClick(highlight: BookHighlight)
    }
}
